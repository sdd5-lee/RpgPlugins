package org.rpg.rpgMob.effect;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.rpg.rpgMob.api.EffectArea;
import org.rpg.rpgMob.api.FloorMark;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 바닥에 칠한 자리. 향하는 쪽으로 긴 반투명한 띠를 나란히 깔아서 모양을 만든다.
 * 밝은 테두리 안의 옅은 바탕 위로 짙은 색이 가운데에서부터 차오르고, 다 찬 순간이 때리는 순간이다.
 */
final class Floor implements FloorMark {

    private static final int BASE_ALPHA = 85;
    private static final int FILL_ALPHA = 120;
    private static final int FLASH_ALPHA = 200;
    private static final int FLASH_TICKS = 7;
    private static final int SHOW_TICKS = 4;
    private static final Color FLASH = Color.fromRGB(255, 240, 210);

    private static final double MIN_STRIP = 0.35;
    private static final double MAX_STRIP = 0.6;
    /** 띠의 너비는 크기의 이만큼. 작을수록 둥글지만 엔티티가 늘어난다. */
    private static final double STRIP = 1 / 9.0;
    /** 직선은 둥근 곳이 없어서 넓은 띠로 충분하다. */
    private static final double LINE_STRIP = 1;
    /** 띠를 따라 바닥의 높이를 재는 간격. */
    private static final double STEP = 0.25;
    private static final int UP = 2;
    private static final int DOWN = 3;
    /** 바닥 블록과 겹쳐 깜빡이지 않게 띄운다. */
    private static final double LIFT = 0.03;
    private static final double FILL_LIFT = 0.05;
    private static final double EDGE_LIFT = 0.07;

    private static final int EDGE_ALPHA = 240;
    private static final double EDGE_WIDTH = 0.12;
    /** 둥근 테두리와 곧은 테두리를 나누는 조각의 길이. */
    private static final double EDGE_PIECE = 1;
    private static final double STRAIGHT_PIECE = 2;

    /** 시작점에서 본 띠의 가운데와 크기. */
    private record Strip(Vector3f center, double length) {
    }

    private final Map<Block, Double> heights = new HashMap<>();
    private final Props props;
    private final EffectArea area;
    private final Location origin;
    private final Quaternionf rotation;
    private final double width;
    private final List<TextDisplay> base;
    private final List<TextDisplay> fill;
    private final List<TextDisplay> edge;

    Floor(Props props, EffectArea area, Color color) {
        this.props = props;
        this.area = area;
        this.origin = area.origin();
        this.rotation = Quads.flat(origin.getYaw());
        boolean straight = area.shape() == EffectArea.Shape.LINE;
        double half = straight ? area.width() / 2 : area.range();
        this.width = 2 * half / Math.ceil(2 * half / (straight ? LINE_STRIP : Math.clamp(half * STRIP, MIN_STRIP, MAX_STRIP)));
        List<Strip> strips = strips(half);
        this.base = place(strips, color, BASE_ALPHA, LIFT, 0);
        this.fill = area.ticks() > 0 ? place(strips, color, FILL_ALPHA, FILL_LIFT, area.ticks()) : List.of();
        this.edge = edges(bright(color));
    }

    private List<TextDisplay> place(List<Strip> strips, Color color, int alpha, double lift, int growTicks) {
        List<TextDisplay> result = new ArrayList<>();
        for (Strip strip : strips) {
            Vector3f center = new Vector3f(strip.center()).add(0, (float) lift, 0);
            var full = Quads.centered(center, rotation, width, strip.length());
            TextDisplay display = props.placeQuad(origin, color.setAlpha(alpha), growTicks > 0 ? Quads.point(new Vector3f(0, (float) lift, 0), rotation) : full);
            if (growTicks > 0) props.moveNew(display, full, growTicks, SHOW_TICKS);
            result.add(display);
        }
        return result;
    }

    // ==========================================
    // 띠로 나누기
    // ==========================================

    private List<Strip> strips(double half) {
        List<Strip> result = new ArrayList<>();
        for (double side = -half + width / 2; side < half; side += width) {
            // 띠의 모서리가 둥근 테두리 밖으로 나가지 않을 만큼만 줄인다
            double outer = Math.min(half, Math.abs(side) + width * 0.3);
            double end = area.shape() == EffectArea.Shape.LINE ? area.range() : Math.sqrt(area.range() * area.range() - outer * outer);
            double start = switch (area.shape()) {
                case LINE -> 0;
                case CIRCLE -> -end;
                case CONE -> Math.max(-end, outer / Math.tan(Math.toRadians(Math.min(area.angle(), 359.9) / 2)));
            };
            cut(side, start, end, result);
        }
        return result;
    }

    /** 바닥의 높이가 달라지는 곳에서 끊는다. 벽이나 낭떠러지에는 칠하지 않는다. */
    private void cut(double side, double start, double end, List<Strip> result) {
        double from = start;
        Double height = null;
        for (double at = start; at < end; at += STEP) {
            Double here = heightAt(area.at(Math.min(at + STEP / 2, end), side));
            if (here == null ? height == null : here.equals(height)) continue;
            add(side, from, at, height, result);
            from = at;
            height = here;
        }
        add(side, from, end, height, result);
    }

    private void add(double side, double from, double to, Double height, List<Strip> result) {
        if (height == null || to - from < 0.05) return;
        Vector3f center = area.at((from + to) / 2, side).subtract(origin).toVector().toVector3f();
        result.add(new Strip(center.add(0, (float) (height - origin.getY()), 0), to - from));
    }

    /** 칠할 바닥이 없으면 null. */
    private Double heightAt(Location place) {
        Block feet = place.getBlock();
        if (heights.containsKey(feet)) return heights.get(feet);
        Double height = null;
        for (int i = UP; i >= -DOWN; i--) {
            Block block = feet.getRelative(0, i, 0);
            if (block.isPassable()) continue;
            if (i < UP) height = block.getBoundingBox().getMaxY();
            break;
        }
        heights.put(feet, height);
        return height;
    }

    // ==========================================
    // 테두리
    // ==========================================

    private List<TextDisplay> edges(Color color) {
        List<TextDisplay> result = new ArrayList<>();
        List<Location> corners = corners();
        for (int i = 1; i < corners.size(); i++) {
            Location from = corners.get(i - 1);
            Location to = corners.get(i);
            Location middle = from.clone().add(to).multiply(0.5);
            Double height = heightAt(middle);
            if (height == null) continue;
            Vector along = to.toVector().subtract(from.toVector());
            Vector3f center = middle.toVector().subtract(origin.toVector()).setY(height - origin.getY() + EDGE_LIFT).toVector3f();
            float yaw = (float) Math.toDegrees(Math.atan2(-along.getX(), along.getZ()));
            result.add(props.placeQuad(origin, color.setAlpha(EDGE_ALPHA), Quads.centered(center, Quads.flat(yaw), EDGE_WIDTH, along.length() + EDGE_WIDTH / 2)));
        }
        return result;
    }

    /** 둘레를 한 바퀴 도는 점. */
    private List<Location> corners() {
        List<Location> result = new ArrayList<>();
        if (area.shape() == EffectArea.Shape.LINE) {
            double side = area.width() / 2;
            double[][] points = {{0, -side}, {area.range(), -side}, {area.range(), side}, {0, side}, {0, -side}};
            result.add(area.at(0, -side));
            for (int i = 1; i < points.length; i++) straight(result, points[i - 1], points[i]);
            return result;
        }
        boolean cone = area.shape() == EffectArea.Shape.CONE;
        double spread = Math.toRadians(cone ? area.angle() : 360);
        int count = Math.clamp(Math.round(spread * area.range() / EDGE_PIECE), 6, 40);
        double[] start = {Math.cos(-spread / 2) * area.range(), Math.sin(-spread / 2) * area.range()};
        if (cone) {
            result.add(area.at(0, 0));
            straight(result, new double[]{0, 0}, start);
        } else result.add(area.at(start[0], start[1]));
        for (int i = 1; i <= count; i++) {
            double angle = spread * ((double) i / count - 0.5);
            result.add(area.at(Math.cos(angle) * area.range(), Math.sin(angle) * area.range()));
        }
        if (cone) straight(result, new double[]{start[0], -start[1]}, new double[]{0, 0});
        return result;
    }

    /** 바닥의 높이를 따라가도록 나누어 잇는다. */
    private void straight(List<Location> result, double[] from, double[] to) {
        int count = Math.max(1, (int) Math.ceil(Math.hypot(to[0] - from[0], to[1] - from[1]) / STRAIGHT_PIECE));
        for (int i = 1; i <= count; i++) {
            double progress = (double) i / count;
            result.add(area.at(from[0] + (to[0] - from[0]) * progress, from[1] + (to[1] - from[1]) * progress));
        }
    }

    private static Color bright(Color color) {
        return color.mixColors(Color.WHITE);
    }

    // ==========================================
    // 바꾸기
    // ==========================================

    @Override
    public void setColor(Color color) {
        base.forEach(display -> display.setBackgroundColor(color.setAlpha(BASE_ALPHA)));
        fill.forEach(display -> display.setBackgroundColor(color.setAlpha(FILL_ALPHA)));
        edge.forEach(display -> display.setBackgroundColor(bright(color).setAlpha(EDGE_ALPHA)));
    }

    @Override
    public void flash() {
        props.removeAll(fill);
        List<TextDisplay> rest = new ArrayList<>(base);
        rest.addAll(edge);
        for (TextDisplay display : rest) {
            display.setBackgroundColor(FLASH.setAlpha(FLASH_ALPHA));
            props.moveNew(display, display.getTransformation(), FLASH.setAlpha(0), FLASH_TICKS);
        }
        props.later(FLASH_TICKS, this::remove);
    }

    @Override
    public void remove() {
        props.removeAll(base);
        props.removeAll(fill);
        props.removeAll(edge);
    }
}
