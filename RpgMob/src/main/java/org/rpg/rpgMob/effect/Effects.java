package org.rpg.rpgMob.effect;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.PointedDripstone;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.rpg.rpgMob.api.EffectArea;
import org.rpg.rpgMob.api.FloorMark;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/** MythicMobs 스킬에 쓰는 이펙트 부품. 보이기만 하고 피해는 주지 않는다. 모두 때리는 자리의 모양을 따라 그린다. */
public final class Effects {

    /** 읽어 둔 부품 하나. */
    @FunctionalInterface
    public interface Effect {
        void play(LivingEntity caster, EffectArea area);
    }

    /** 점과 점 사이의 간격. */
    private static final double GAP = 0.6;
    private static final int MAX_TIME = 400;
    private static final int VANISH_TICKS = 5;
    /** 둥근 빛을 나누는 조각의 길이. 짧을수록 둥글지만 엔티티가 늘어난다. */
    private static final double RING_PIECE = 1.8;
    private static final double ARC_PIECE = 0.8;
    /** 이보다 낮으면 유저가 밑에서 볼 일이 없다. */
    private static final double EYES = 1.5;

    private final Plugin plugin;
    private final Props props;

    public Effects(Plugin plugin) {
        this.plugin = plugin;
        this.props = new Props(plugin);
    }

    public FloorMark markFloor(EffectArea area, Color color) {
        return new Floor(props, area, color);
    }

    public void clear() {
        props.clear();
    }

    /**
     * 부품을 읽는다.
     *
     * @param source 부품에 적은 값. 적지 않은 것은 null
     * @return 이펙트 부품이 아니면 null
     * @throws IllegalArgumentException 값이 잘못되었으면
     */
    public Effect read(String name, Function<String, String> source) {
        Options options = new Options(source);
        Effect effect = switch (name.toLowerCase(Locale.ROOT)) {
            case "rpgfxspray" -> spray(options);
            case "rpgfxwave" -> wave(options);
            case "rpgfxring" -> ring(options);
            case "rpgfxslash" -> slash(options);
            case "rpgfxarc" -> arc(options);
            case "rpgfxgather" -> gather(options);
            case "rpgfxorbs" -> orbs(options);
            case "rpgfxspikes" -> spikes(options);
            case "rpgfxfall" -> fall(options);
            case "rpgfxlaunch" -> launch(options);
            case "rpgfxbeam" -> beam(options);
            case "rpgfxshake" -> shake(options);
            case "rpgfxswell" -> swell(options);
            default -> null;
        };
        return effect == null ? null : resized(options, effect);
    }

    /** {@code shape, range, angle, width}를 적으면 때리는 자리 대신 그 크기로, {@code on=caster}면 몬스터의 발밑에 그린다. */
    private static Effect resized(Options options, Effect effect) {
        EffectArea.Shape shape = options.choice(EffectArea.Shape.class, "shape", null);
        double range = options.number("range", 0, 0, 60);
        double angle = options.number("angle", 0, 0, 360);
        double width = options.number("width", 0, 0, 60);
        boolean onCaster = options.text("on", "area").equals("caster");
        return (caster, area) -> effect.play(caster, new EffectArea(shape != null ? shape : area.shape(), onCaster ? caster.getLocation() : area.origin(),
                range > 0 ? range : area.range(), angle > 0 ? angle : area.angle(), width > 0 ? width : area.width(), area.ticks()));
    }

    /** {@code time}을 적지 않으면 자리에 주어진 시간을 쓴다. 예고 이펙트가 때리는 순간과 저절로 맞는다. */
    private static int time(Options options, EffectArea area, int fallback) {
        return options.whole("time", area.ticks() > 0 ? area.ticks() : fallback, 1, MAX_TIME);
    }

    private static double random(double from, double to) {
        return from + Math.random() * (to - from);
    }

    // ==========================================
    // 자리 안의 점
    // ==========================================

    private static Location randomSpot(EffectArea area, boolean edge) {
        double near = edge ? 0.85 : 0;
        if (area.shape() == EffectArea.Shape.LINE) {
            double side = edge ? (Math.random() < 0.5 ? -1 : 1) * random(near, 1) : random(-1, 1);
            return area.at(Math.random() * area.range(), side * area.width() / 2);
        }
        // 넓이에 고르게 퍼지도록 제곱근을 쓴다
        return polar(area, Math.sqrt(random(near * near, 1)) * area.range(), random(-0.5, 0.5) * spread(area));
    }

    private static double spread(EffectArea area) {
        return area.shape() == EffectArea.Shape.CIRCLE ? 360 : area.angle();
    }

    /** @param degrees 향하는 쪽에서 돌아간 각도 */
    private static Location polar(EffectArea area, double distance, double degrees) {
        double angle = Math.toRadians(degrees);
        return area.at(Math.cos(angle) * distance, Math.sin(angle) * distance);
    }

    /** 시작점에서 {@code distance}만큼 나아간 앞줄. */
    private static List<Location> front(EffectArea area, double distance, double gap) {
        List<Location> result = new ArrayList<>();
        if (area.shape() == EffectArea.Shape.LINE) {
            int count = Math.max(1, (int) Math.round(area.width() / gap));
            for (int i = 0; i <= count; i++) result.add(area.at(distance, area.width() * ((double) i / count - 0.5)));
            return result;
        }
        double spread = spread(area);
        int count = Math.max(4, (int) Math.round(Math.toRadians(spread) * distance / gap));
        for (int i = 0; i <= count; i++) result.add(polar(area, distance, spread * ((double) i / count - 0.5)));
        return result;
    }

    // ==========================================
    // 파티클
    // ==========================================

    /** 자리 전체에 흩뿌린다. */
    private Effect spray(Options options) {
        Paint paint = Paint.read(options);
        double amount = options.number("amount", 6, 0.01, 200);
        double height = options.number("height", 0.3, 0, 30);
        boolean edge = options.isTrue("edge");
        return (caster, area) -> props.every(time(options, area, 1), tick -> {
            int count = (int) amount + (Math.random() < amount % 1 ? 1 : 0);
            for (int i = 0; i < count; i++) paint.at(randomSpot(area, edge).add(0, 0.1 + Math.random() * height, 0));
        });
    }

    /** 시작점에서 끝까지 퍼져 나간다. */
    private Effect wave(Options options) {
        Paint paint = Paint.read(options);
        double height = options.number("height", 0.2, 0, 30);
        double gap = options.number("gap", GAP, 0.1, 10);
        boolean outward = options.isTrue("outward");
        return (caster, area) -> {
            int time = time(options, area, 6);
            props.every(time, tick -> {
                for (Location spot : front(area, area.range() * (tick + 1) / time, gap)) {
                    Vector away = spot.toVector().subtract(area.origin().toVector()).setY(0);
                    spot.add(0, height, 0);
                    if (outward && away.lengthSquared() > 0.01) paint.toward(spot, away.normalize());
                    else paint.at(spot);
                }
            });
        };
    }

    /** 한쪽 끝에서 다른 쪽 끝까지 훑는다. */
    private Effect slash(Options options) {
        Paint paint = Paint.read(options);
        double from = options.number("height", 1, 0, 30);
        double to = options.number("end", from, 0, 30);
        double inner = options.number("inner", 0.5, 0, 1);
        double gap = options.number("gap", 0.4, 0.1, 10);
        boolean left = options.isTrue("left");
        return (caster, area) -> {
            int time = time(options, area, 4);
            double spread = spread(area);
            int steps = Math.max(time, (int) Math.ceil(Math.toRadians(spread) * area.range() / gap));
            props.every(time, tick -> {
                for (int step = steps * tick / time; step < steps * (tick + 1) / time; step++) {
                    double progress = (double) step / steps;
                    double degrees = spread * (left ? 0.5 - progress : progress - 0.5);
                    // 바깥쪽 끝이 앞서고 안쪽은 비어서 초승달처럼 보인다
                    for (double at = crescent(inner, progress); at <= 1; at += gap / area.range()) paint.at(polar(area, area.range() * at, degrees).add(0, from + (to - from) * progress, 0));
                }
            });
        };
    }

    /** 자리의 둘레에서 몬스터에게 빨려 든다. */
    private Effect gather(Options options) {
        Color color = options.color("color", "FFFFFF");
        double amount = options.number("amount", 3, 0.01, 100);
        double height = options.number("height", 3, 0, 30);
        int flight = options.whole("flight", 12, 1, 100);
        return (caster, area) -> props.every(time(options, area, 20), tick -> {
            if (!caster.isValid()) return;
            Location heart = caster.getLocation().add(0, caster.getHeight() * 0.6, 0);
            int count = (int) amount + (Math.random() < amount % 1 ? 1 : 0);
            for (int i = 0; i < count; i++) {
                Location spot = randomSpot(area, true).add(0, Math.random() * height, 0);
                spot.getWorld().spawnParticle(Particle.TRAIL, spot, 1, 0.1, 0.1, 0.1, 0, new Particle.Trail(heart, color, flight), true);
            }
        });
    }

    // ==========================================
    // 빛의 면
    // ==========================================

    /** 빛의 벽이 시작점에서 끝까지 퍼진다. */
    private Effect ring(Options options) {
        Color color = options.color("color", "FFFFFF");
        Color to = options.color("to", options.text("color", "FFFFFF"));
        double height = options.number("height", 1.5, 0.05, 30);
        double lift = options.number("lift", 0, 0, 30);
        int alpha = options.whole("alpha", 200, 1, 255);
        return (caster, area) -> {
            int time = time(options, area, 7);
            boolean straight = area.shape() == EffectArea.Shape.LINE;
            double spread = spread(area);
            int count = straight ? 1 : Math.clamp(Math.round(Math.toRadians(spread) * area.range() / RING_PIECE), 8, 36);
            for (int i = 0; i < count; i++) {
                double degrees = straight ? 0 : spread * ((i + 0.5) / count - 0.5);
                Vector out = polar(area, 1, degrees).subtract(area.origin()).toVector();
                double widening = straight ? 0 : 2 * Math.tan(Math.toRadians(spread / count / 2)) * 1.03;
                for (int face = 0; face < 2; face++) {
                    Quaternionf rotation = new Quaternionf().rotateY((float) (Math.atan2(out.getX(), out.getZ()) + Math.PI * face));
                    double near = Math.min(0.6, area.range() / 2);
                    TextDisplay wall = props.placeQuad(area.origin(), color.setAlpha(alpha), wall(out, rotation, near, straight ? area.width() : near * widening, lift, height));
                    props.moveNew(wall, wall(out, rotation, area.range(), straight ? area.width() : area.range() * widening, lift, height * 0.35), to.setAlpha(alpha / 3), time);
                    props.later(time + 1, () -> props.remove(wall));
                }
            }
        };
    }

    private static Transformation wall(Vector out, Quaternionf rotation, double distance, double width, double lift, double height) {
        return Quads.centered(new Vector3f((float) (out.getX() * distance), (float) (lift + height / 2), (float) (out.getZ() * distance)), rotation, width, height);
    }

    /** 초승달 모양의 빛이 한쪽 끝에서 다른 쪽 끝까지 휩쓸고 스러진다. */
    private Effect arc(Options options) {
        Color color = options.color("color", "FFFFFF");
        Color to = options.color("to", options.text("color", "FFFFFF"));
        Color core = options.has("core") ? options.color("core", null) : null;
        double from = options.number("height", 1, 0, 30);
        double end = options.number("end", from, 0, 30);
        double inner = options.number("inner", 0.5, 0, 1);
        int alpha = options.whole("alpha", 190, 1, 255);
        int fade = options.whole("fade", 6, 1, 100);
        boolean left = options.isTrue("left");
        return (caster, area) -> {
            int time = time(options, area, 4);
            double spread = spread(area);
            int count = Math.clamp(Math.round(Math.toRadians(spread) * area.range() / ARC_PIECE), 6, 48);
            double width = 2 * area.range() * Math.tan(Math.toRadians(spread / count / 2)) * 1.03;
            int faces = Math.max(from, end) > EYES ? 2 : 1;
            for (int i = 0; i < count; i++) {
                double progress = (i + 0.5) / count;
                double degrees = spread * (left ? 0.5 - progress : progress - 0.5);
                double height = from + (end - from) * progress;
                double start = area.range() * crescent(inner, progress);
                props.later((int) (progress * time), () -> {
                    blade(area, degrees, start, area.range(), width, height, faces, color.setAlpha(alpha), to, fade);
                    if (core != null) blade(area, degrees, Math.max(start, area.range() * 0.9), area.range(), width, height + 0.02, faces, core.setAlpha(255), to, fade);
                });
            }
        };
    }

    /** 납작한 날 한 조각. 면이 하나면 위에서만 보인다. */
    private void blade(EffectArea area, double degrees, double start, double end, double width, double height, int faces, Color color, Color to, int fade) {
        for (int face = 0; face < faces; face++) {
            Quaternionf rotation = Quads.flat(area.origin().getYaw() - (float) degrees).rotateY((float) Math.PI * face);
            TextDisplay blade = props.placeQuad(area.origin(), color, blade(area, degrees, start, end, width, height, rotation));
            props.moveNew(blade, blade(area, degrees, end - 0.05, end, width, height, rotation), to.setAlpha(0), fade + 2);
            props.later(fade + 2, () -> props.remove(blade));
        }
    }

    private static Transformation blade(EffectArea area, double degrees, double start, double end, double width, double height, Quaternionf rotation) {
        Vector3f center = polar(area, (start + end) / 2, degrees).subtract(area.origin()).toVector().toVector3f().add(0, (float) height, 0);
        return Quads.centered(center, rotation, width, end - start);
    }

    /** 빛 덩이가 날아가는 쪽. IN은 둘레에서 몬스터에게, OUT은 가운데에서 둘레로, UP은 그 자리에서 위로. */
    private enum Flow { IN, OUT, UP }

    /** 네모난 빛 덩이가 날아간다. */
    private Effect orbs(Options options) {
        Color color = options.color("color", "FFFFFF");
        Color core = options.color("core", "FFFFFF");
        Flow flow = options.choice(Flow.class, "move", Flow.IN);
        int amount = options.whole("amount", 12, 1, 100);
        double size = options.number("size", 0.35, 0.02, 5);
        double height = options.number("height", 2.5, 0, 30);
        int flight = options.whole("flight", 12, 3, 59);
        return (caster, area) -> {
            int time = time(options, area, 1);
            props.every(time, tick -> {
                Location heart = caster.getLocation().add(0, caster.getHeight() * 0.6, 0);
                for (int i = amount * tick / time; i < amount * (tick + 1) / time; i++) {
                    Location spot = randomSpot(area, flow != Flow.UP).add(0, Math.random() * height, 0);
                    switch (flow) {
                        case IN -> orb(spot, heart, color, core, size, flight);
                        case OUT -> orb(area.origin().add(0, 0.8, 0), spot, color, core, size, flight);
                        case UP -> orb(spot, spot.clone().add(0, height, 0), color, core, size, flight);
                    }
                }
            });
        };
    }

    private void orb(Location from, Location to, Color color, Color core, double size, int flight) {
        orbLayer(from, to, color.setAlpha(130), size, 0, flight);
        orbLayer(from, to, core.setAlpha(255), size * 0.5, 0.03, flight);
    }

    private void orbLayer(Location from, Location to, Color color, double size, double front, int flight) {
        Vector3f center = new Vector3f(0, 0, (float) front);
        TextDisplay orb = props.placeQuad(from, color, Quads.centered(center, new Quaternionf(), size, size));
        orb.setBillboard(Display.Billboard.CENTER);
        props.flyNew(orb, to, flight);
        props.moveNew(orb, Quads.centered(center, new Quaternionf(), size * 0.2, size * 0.2), flight);
        props.later(flight + 1, () -> props.remove(orb));
    }

    /** 가운데가 두껍고 양쪽 끝이 가는 초승달의 안쪽 선. 반지름을 1로 본 거리다. */
    private static double crescent(double inner, double progress) {
        return inner + (1 - inner) * Math.abs(progress * 2 - 1) * 0.8;
    }

    // ==========================================
    // 디스플레이
    // ==========================================

    /** 땅에서 솟았다가 가라앉는다. */
    private Effect spikes(Options options) {
        List<BlockData> blocks = options.blocks("block", "STONE");
        int amount = options.whole("amount", 8, 1, 60);
        double height = options.number("height", 1.5, 0.1, 20);
        double size = options.number("size", 0.6, 0.05, 10);
        double lean = options.number("lean", 20, -90, 90);
        int spread = options.whole("spread", 4, 0, 60);
        int hold = options.whole("hold", 12, 1, MAX_TIME);
        int rise = options.whole("grow", 3, 1, 60);
        int sink = options.whole("sink", 8, 1, 60);
        boolean edge = options.isTrue("edge");
        boolean hanging = options.isTrue("hanging");
        double drop = options.number("drop", 3, 0, 30);
        return (caster, area) -> {
            for (int i = 0; i < amount; i++) {
                Location spot = edge ? edgeSpot(area, i, amount) : scattered(area, i, amount);
                double far = spot.distance(area.origin()) / Math.max(0.1, area.range());
                BlockData block = blocks.get(ThreadLocalRandom.current().nextInt(blocks.size())).clone();
                if (hanging && block instanceof PointedDripstone tooth) tooth.setVerticalDirection(BlockFace.DOWN);
                float tall = (float) (height * random(0.75, 1.15));
                float wide = (float) (size * random(0.85, 1.15));
                Vector away = spot.toVector().subtract(area.origin().toVector()).setY(0);
                Quaternionf tilt = tilt(away, lean * random(0.4, 1)).rotateY((float) random(0, Math.PI * 2));
                props.later((int) Math.round(far * spread), () -> {
                    if (hanging) bite(spot, block, tilt, wide, tall, (float) drop, rise, hold);
                    else sprout(spot, block, tilt, wide, tall, rise, hold, sink);
                });
            }
        };
    }

    private void sprout(Location spot, BlockData block, Quaternionf tilt, float wide, float tall, int rise, int hold, int sink) {
        Transformation buried = block(tilt, wide, tall, -tall - 0.3f);
        BlockDisplay display = props.place(BlockDisplay.class, spot, each -> {
            each.setBlock(block);
            each.setTransformation(buried);
        });
        props.moveNew(display, block(tilt, wide, tall, -0.15f), rise + 2);
        props.later(rise + hold, () -> props.move(display, buried, sink));
        props.later(rise + hold + sink, () -> props.remove(display));
    }

    /** 위에서 내려와 다문다. */
    private void bite(Location spot, BlockData block, Quaternionf tilt, float wide, float tall, float drop, int fall, int hold) {
        BlockDisplay display = props.place(BlockDisplay.class, spot, each -> {
            each.setBlock(block);
            each.setTransformation(block(new Quaternionf(tilt).conjugate(), wide, tall, drop));
        });
        props.moveNew(display, block(new Quaternionf(tilt).conjugate(), wide, tall, 0.6f), fall + 2);
        props.later(fall + hold, () -> props.remove(display));
    }

    /** 바닥의 가운데를 축으로 기울인 블록. */
    private static Transformation block(Quaternionf tilt, float wide, float tall, float up) {
        Vector3f corner = tilt.transform(new Vector3f(-wide / 2, up, -wide / 2));
        return new Transformation(corner, new Quaternionf(tilt), new Vector3f(wide, tall, wide), new Quaternionf());
    }

    private static Quaternionf tilt(Vector away, double degrees) {
        if (away.lengthSquared() < 0.01) return new Quaternionf();
        Vector axis = away.clone().normalize().crossProduct(new Vector(0, 1, 0)).multiply(-1);
        return new Quaternionf().rotateAxis((float) Math.toRadians(degrees), axis.toVector3f());
    }

    /** 차례대로 나눠 놓아서 한곳에 뭉치지 않게 한다. */
    private static Location scattered(EffectArea area, int index, int total) {
        double along = (index + Math.random()) / total;
        if (area.shape() == EffectArea.Shape.LINE) return area.at(along * area.range(), random(-0.4, 0.4) * area.width());
        double turn = (index * 0.618034) % 1; // 황금비로 돌리면 고르게 퍼진다
        return polar(area, Math.sqrt(along) * area.range() * 0.92, (turn - 0.5) * spread(area) * 0.95);
    }

    private static Location edgeSpot(EffectArea area, int index, int total) {
        double turn = area.shape() == EffectArea.Shape.CIRCLE ? (double) index / total : total == 1 ? 0.5 : (double) index / (total - 1);
        if (area.shape() == EffectArea.Shape.LINE) return area.at(area.range() * (index / 2 * 2 + 1) / total, (index % 2 == 0 ? -0.5 : 0.5) * area.width());
        return polar(area, area.range() * 0.9, (turn - 0.5) * spread(area) * 0.95);
    }

    /** 하늘에서 떨어져 꽂힌다. 때리는 순간에 땅에 닿는다. */
    private Effect fall(Options options) {
        ItemStack item = new ItemStack(options.item("item", "IRON_SWORD"));
        int amount = options.whole("amount", 1, 1, 40);
        double height = options.number("height", 16, 0, 100);
        double size = options.number("size", 4, 0.1, 20);
        double turn = options.number("turn", 135, -360, 360);
        double deep = options.number("deep", 0.3, -10, 10);
        int drop = options.whole("drop", 6, 1, 100);
        int hold = options.whole("hold", 15, 1, MAX_TIME);
        boolean edge = options.isTrue("edge");
        return (caster, area) -> {
            int time = time(options, area, 20);
            Quaternionf rotation = new Quaternionf().rotateY((float) Math.toRadians(180 - area.origin().getYaw())).rotateZ((float) Math.toRadians(turn));
            Vector3f scale = new Vector3f((float) size);
            float half = (float) (size * 0.7 - deep);
            Transformation ground = new Transformation(new Vector3f(0, half, 0), rotation, scale, new Quaternionf());
            Transformation above = new Transformation(new Vector3f(0, half + (float) height, 0), rotation, scale, new Quaternionf());
            Transformation gone = new Transformation(new Vector3f(0, half, 0), rotation, new Vector3f(0.01f), new Quaternionf());
            for (int i = 0; i < amount; i++) {
                Location spot = edge ? edgeSpot(area, i, amount) : amount > 1 ? scattered(area, i, amount) : area.origin();
                ItemDisplay display = props.place(ItemDisplay.class, spot, each -> {
                    each.setItemStack(item);
                    each.setTransformation(above);
                });
                props.later(Math.max(2, time - drop), () -> props.move(display, ground, Math.min(drop, Math.max(1, time - 2))));
                vanish(display, gone, time + hold);
            }
        };
    }

    /** 몬스터에게서 자리의 끝까지 날아간다. */
    private Effect launch(Options options) {
        ItemStack item = new ItemStack(options.item("item", "IRON_SWORD"));
        double size = options.number("size", 3, 0.1, 20);
        double height = options.number("height", 1.2, 0, 30);
        double turn = options.number("turn", -45, -360, 360);
        return (caster, area) -> {
            int time = time(options, area, 4);
            // 그림의 오른쪽을 향하는 쪽으로 돌린 다음, 비스듬한 무기를 눕힌다
            Quaternionf rotation = new Quaternionf().rotateY((float) Math.toRadians(-90 - area.origin().getYaw())).rotateZ((float) Math.toRadians(turn));
            Vector3f scale = new Vector3f((float) size);
            Vector3f end = area.at(area.range(), 0).subtract(area.origin()).toVector().toVector3f().add(0, (float) height, 0);
            ItemDisplay display = props.place(ItemDisplay.class, area.origin(), each -> {
                each.setItemStack(item);
                each.setTransformation(new Transformation(new Vector3f(0, (float) height, 0), rotation, scale, new Quaternionf()));
            });
            props.moveNew(display, new Transformation(end, rotation, scale, new Quaternionf()), time + 2);
            vanish(display, new Transformation(end, rotation, new Vector3f(0.01f), new Quaternionf()), time + 2);
        };
    }

    private void vanish(Display display, Transformation gone, int after) {
        props.later(after, () -> props.move(display, gone, VANISH_TICKS));
        props.later(after + VANISH_TICKS, () -> props.remove(display));
    }

    /** 하늘까지 서는 빛기둥. */
    private Effect beam(Options options) {
        Color color = options.color("color", "FFFFFF");
        Color core = options.color("core", "FFFFFF");
        double height = options.number("height", 12, 0.5, 100);
        double thick = options.number("thick", 0, 0, 30);
        int alpha = options.whole("alpha", 110, 1, 255);
        int grow = options.whole("grow", 3, 1, 100);
        int fade = options.whole("fade", 6, 1, 100);
        return (caster, area) -> {
            int time = time(options, area, 8);
            double full = thick > 0 ? thick : area.range() * 1.4;
            layer(area.origin(), color, alpha, full, height, 0, grow, time, fade);
            layer(area.origin(), core, Math.min(255, alpha + 60), full * 0.45, height, 0.02, grow, time, fade);
        };
    }

    /** 늘 유저를 향해 서는 빛의 면 하나. */
    private void layer(Location place, Color color, int alpha, double thick, double height, double front, int grow, int time, int fade) {
        Vector3f center = new Vector3f(0, (float) height / 2, (float) front);
        Transformation thin = Quads.centered(center, new Quaternionf(), 0.01, height);
        TextDisplay display = props.placeQuad(place, color.setAlpha(alpha), thin);
        display.setBillboard(Display.Billboard.VERTICAL);
        props.moveNew(display, Quads.centered(center, new Quaternionf(), thick, height), grow + 2);
        props.later(Math.max(grow + 2, time), () -> props.move(display, thin, fade));
        props.later(Math.max(grow + 2, time) + fade, () -> props.remove(display));
    }

    // ==========================================
    // 몸
    // ==========================================

    /** 가까운 유저의 화면을 흔든다. 다치지는 않는다. */
    private Effect shake(Options options) {
        int times = options.whole("times", 1, 1, 20);
        double reach = options.number("reach", 16, 1, 100);
        return (caster, area) -> props.every(times * 4, tick -> {
            if (tick % 4 != 0) return;
            for (Player player : area.origin().getWorld().getPlayers()) {
                if (player.getLocation().distanceSquared(area.origin()) <= reach * reach) player.sendHurtAnimation((float) random(0, 360));
            }
        });
    }

    /** 몸이 부풀었다가 돌아온다. */
    private Effect swell(Options options) {
        double scale = options.number("scale", 1.3, 0.1, 5);
        int back = options.whole("back", 4, 1, 100);
        NamespacedKey key = new NamespacedKey(plugin, "swell");
        return (caster, area) -> {
            AttributeInstance size = caster.getAttribute(Attribute.SCALE);
            if (size == null) return;
            int time = time(options, area, 20);
            props.every(time + back, tick -> {
                size.getModifiers().stream().filter(each -> each.getKey().equals(key)).toList().forEach(size::removeModifier);
                double progress = tick < time ? (double) (tick + 1) / time : 1 - (double) (tick - time + 1) / back;
                if (progress > 0) size.addModifier(new AttributeModifier(key, (scale - 1) * progress, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
            });
        };
    }
}
