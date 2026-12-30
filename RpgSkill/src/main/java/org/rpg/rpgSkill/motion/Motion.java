package org.rpg.rpgSkill.motion;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntConsumer;

/**
 * 어두운 곳에서도 빛나는 점과 반투명한 띠로 그리는 움직임. 기본 공격과 스킬이 함께 쓴다.
 * 점은 정한 자리까지 움직이다 사라지므로, 적은 수로도 궤적처럼 보인다.
 */
public final class Motion {

    private static final Vector UP = new Vector(0, 1, 0);
    /** 한 번에 그리는 점의 한도. 스킬이 겹쳐도 화면이 느려지지 않게 한다. */
    private static final int MOST_POINTS = 48;

    private final Plugin plugin;
    private final Ribbons ribbons;

    public Motion(Plugin plugin) {
        this.plugin = plugin;
        this.ribbons = new Ribbons(plugin);
    }

    public void clear() {
        ribbons.clear();
    }

    /** 점 하나. duration틱 동안 to로 움직인다. */
    public static void dot(Location from, Location to, Color color, int duration) {
        from.getWorld().spawnParticle(Particle.TRAIL, from, 1, 0, 0, 0, 0, new Particle.Trail(to, color, duration));
    }

    /** 흰색 쪽으로 섞은 밝은 색. */
    public static Color bright(Color color) {
        return color.mixColors(Color.WHITE);
    }

    /** 0, 1, 2 ... count-1을 1틱마다 하나씩. 나간 유저의 그림은 멈춘다. */
    private void frames(Player player, int count, IntConsumer frame) {
        frame.accept(0);
        for (int i = 1; i < count; i++) {
            int index = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && !player.isDead()) frame.accept(index);
            }, i);
        }
    }

    private static Vector look(Player player, boolean flat) {
        Location eye = player.getEyeLocation();
        if (flat) eye.setPitch(0);
        return eye.getDirection();
    }

    /** 바라보는 쪽의 오른쪽. 위나 아래를 똑바로 봐도 정해진다. */
    private static Vector right(Player player) {
        double yaw = Math.toRadians(player.getLocation().getYaw());
        return new Vector(-Math.cos(yaw), 0, -Math.sin(yaw));
    }

    /**
     * 칼날이 지나간 초승달. 한쪽 끝에서 다른 쪽 끝까지 몇 틱에 걸쳐 그린다.
     *
     * @param angle 도(°). 360이면 한 바퀴
     * @param tilt  기울기(°). 0이면 옆으로 벤다. 오른쪽에서 시작하면 -90이, 왼쪽에서 시작하면 90이 위에서 아래로 내려친다
     */
    public void slash(Player player, double radius, double angle, double tilt, boolean fromLeft, Color color, int ticks) {
        boolean flat = angle > 180;
        Vector forward = look(player, flat);
        Vector right = right(player);
        Vector up = right.clone().crossProduct(forward).normalize();
        double lean = Math.toRadians(tilt);
        Vector side = right.multiply(Math.cos(lean)).add(up.multiply(-Math.sin(lean)));
        if (fromLeft) side = side.multiply(-1);
        Vector across = side;
        // 눈높이에서 베면 자기 눈에는 줄 하나로만 보이므로, 베는 면에서 아래나 오른쪽으로 조금 비켜난다
        Vector aside = forward.clone().crossProduct(across).normalize();
        if (aside.getY() > 0.01 || Math.abs(aside.getY()) <= 0.01 && aside.dot(right(player)) < 0) aside.multiply(-1);
        Location center = player.getEyeLocation().add(aside.multiply(0.65));
        int points = (int) Math.clamp(Math.toRadians(angle) * radius * 2.2, 10, MOST_POINTS);
        Color light = bright(color);
        int blades = (int) Math.clamp(Math.round(angle / 20), 4, 16);
        double step = Math.toRadians(angle) / blades;
        frames(player, ticks, frame -> {
            for (int i = blades * frame / ticks; i < blades * (frame + 1) / ticks; i++) {
                double turn = Math.toRadians(angle) / 2 - step * (i + 0.5);
                double wide = angle >= 360 ? radius * 0.2 : Math.max(0.08, Math.sin(Math.PI * (i + 0.5) / blades) * Math.min(0.75, radius * 0.24));
                arc(center, forward, across, turn, step, radius, wide, radius + 0.2, 0.02, color, true, 5);
            }
            for (int i = points * frame / ticks; i < points * (frame + 1) / ticks; i++) {
                double part = (i + 0.5) / points;
                // 뒤로 갈수록 바깥으로 살짝 밀려 칼바람처럼 보인다
                Vector ray = turn(forward, across, Math.toRadians(angle) * (0.5 - part));
                Vector next = turn(forward, across, Math.toRadians(angle) * (0.5 - Math.min(1, part + 0.12)));
                double thick = Math.sin(Math.PI * part) * Math.min(0.7, radius * 0.2);
                dot(center.clone().add(ray.clone().multiply(radius)), center.clone().add(next.clone().multiply(radius + 0.25)), color, 7);
                dot(center.clone().add(ray.multiply(radius - thick)), center.clone().add(next.multiply(radius - thick * 0.4)), light, 5);
            }
        });
    }

    /** 둥근 띠의 한 조각. 바깥 테두리가 radius에서 toRadius로 움직인다. */
    private void arc(Location center, Vector forward, Vector side, double turn, double step, double radius, double width,
                     double toRadius, double toWidth, Color color, boolean bothSides, int ticks) {
        Vector out = turn(forward, side, turn);
        Vector along = turn(forward, side, turn + Math.PI / 2);
        double chord = 2 * Math.tan(step / 2) * 1.03;
        ribbons.draw(center, new Ribbons.Shape(out.clone().multiply(radius - width / 2), along, out, chord * radius, width),
                new Ribbons.Shape(out.clone().multiply(toRadius - toWidth / 2), along, out, chord * toRadius, toWidth), color, bothSides, ticks);
    }

    /** 곧은 띠. 서로 엇갈린 두 장이라 어느 쪽에서도 보인다. */
    private void beam(Location from, Vector path, double width, Color color) {
        Vector along = path.clone().normalize();
        Vector side = side(along);
        Vector up = side.clone().crossProduct(along).normalize();
        Vector middle = path.clone().multiply(0.5);
        for (Vector out : List.of(side, up)) {
            ribbons.draw(from, new Ribbons.Shape(middle, along, out, path.length(), width),
                    new Ribbons.Shape(middle.clone().multiply(1.3), along, out, path.length() * 0.7, 0.01), color, true, 5);
        }
    }

    private static Vector turn(Vector forward, Vector side, double angle) {
        return forward.clone().multiply(Math.cos(angle)).add(side.clone().multiply(Math.sin(angle)));
    }

    /** 앞으로 내지르는 창끝. 가운데 줄기와 그 둘레를 도는 두 줄. */
    public void thrust(Player player, double length, Color color) {
        Vector forward = player.getEyeLocation().getDirection();
        Location from = player.getEyeLocation().subtract(0, 0.35, 0).add(forward.clone().multiply(0.8));
        spiral(from, from.clone().add(forward.clone().multiply(length)), 0.28, color);
        Location tip = from.clone().add(forward.clone().multiply(length));
        hoop(tip, forward, 0.1, 0.7, 10, bright(color), 6);
    }

    /**
     * 몸 앞에 세운 방패를 앞으로 밀친다. 여덟 모로 난 판이 커지며 나아가고 앞쪽의 공기가 둥글게 밀려난다.
     * 눈에 너무 가까우면 자기 화면을 가려서, 한 걸음 앞의 가슴 높이에서 얇게 시작한다.
     */
    public void push(Player player, double distance, Color color) {
        Vector forward = player.getEyeLocation().getDirection();
        Vector side = side(forward);
        Vector up = side.clone().crossProduct(forward).normalize();
        Location body = player.getEyeLocation().subtract(0, 0.5, 0).add(forward.clone().multiply(1.3));
        int parts = 8;
        double step = 2 * Math.PI / parts;
        double chord = 2 * Math.tan(step / 2) * 1.03;
        double from = 0.55;
        double to = 1.15;
        Vector ahead = forward.clone().multiply(distance);
        for (int i = 0; i < parts; i++) {
            Vector out = turn(side, up, step * i);
            Vector along = turn(side, up, step * i + Math.PI / 2);
            ribbons.draw(body, new Ribbons.Shape(out.clone().multiply(from * 0.85), along, out, chord * from, from * 0.3),
                    new Ribbons.Shape(ahead.clone().add(out.clone().multiply(to)), along, out, chord * to, 0.03), color, true, 5);
        }
        for (int i = 0; i < 18; i++) {
            Vector out = turn(side, up, 2 * Math.PI * i / 18);
            Location edge = body.clone().add(out.clone().multiply(from));
            dot(edge, edge.clone().add(ahead).add(out.multiply(0.5)), i % 2 == 0 ? color : bright(color), 7);
        }
        hoop(body.clone().add(ahead), forward, 0.2, 1.3, 16, bright(color), 8);
    }

    /** 두 자리를 잇는 빛줄기와 그 둘레를 도는 두 줄. */
    public void spiral(Location from, Location to, double radius, Color color) {
        Vector path = to.toVector().subtract(from.toVector());
        double length = path.length();
        if (length < 0.1) return;
        Vector forward = path.clone().multiply(1 / length);
        beam(from, path, radius * 0.7, color);
        Vector side = side(forward);
        Vector up = side.clone().crossProduct(forward);
        int points = (int) Math.clamp(length * 3, 6, MOST_POINTS);
        Color light = bright(color);
        for (int i = 0; i < points; i++) {
            Location core = from.clone().add(path.clone().multiply((double) i / points));
            dot(core, core.clone().add(forward.clone().multiply(0.5)), light, 6);
            double angle = i * 0.8;
            for (int arm = 0; arm < 2; arm++) {
                Vector out = side.clone().multiply(Math.cos(angle + arm * Math.PI)).add(up.clone().multiply(Math.sin(angle + arm * Math.PI)));
                dot(core.clone().add(out.clone().multiply(radius)), core.clone().add(out.multiply(radius * 1.8)), color, 8);
            }
        }
    }

    private static Vector side(Vector forward) {
        Vector side = forward.clone().crossProduct(UP);
        return side.lengthSquared() < 0.001 ? new Vector(1, 0, 0) : side.normalize();
    }

    /** 어느 쪽이든 바라보게 세운 고리. from에서 to 크기로 퍼진다. */
    public void hoop(Location center, Vector forward, double from, double to, int points, Color color, int duration) {
        Vector side = side(forward);
        Vector up = side.clone().crossProduct(forward).normalize();
        for (int i = 0; i < points; i++) {
            Vector out = turn(side, up, 2 * Math.PI * i / points);
            dot(center.clone().add(out.clone().multiply(from)), center.clone().add(out.multiply(to)), color, duration);
        }
    }

    /** 바닥에서 바깥으로 퍼지는 충격파. */
    public void shockwave(Location center, double radius, Color color) {
        Location floor = center.clone().add(0, 0.15, 0);
        int points = (int) Math.clamp(radius * 7, 12, MOST_POINTS);
        // 바닥의 띠는 위에서만 보면 된다
        for (int i = 0; i < 14; i++) {
            arc(floor, new Vector(1, 0, 0), new Vector(0, 0, 1), 2 * Math.PI * i / 14, 2 * Math.PI / 14, radius * 0.4, Math.min(0.5, radius * 0.2), radius, 0.04, color, false, 7);
        }
        hoop(floor, UP, radius * 0.25, radius, points, color, 9);
        hoop(floor.clone().add(0, 0.1, 0), UP, radius * 0.1, radius * 0.65, points / 2, bright(color), 7);
    }

    /** 앞으로 퍼져 나가는 부채꼴 물결. */
    public void wave(Player player, double range, double angle, Color color) {
        Vector forward = look(player, true);
        Vector right = right(player);
        Location center = player.getLocation().add(0, 0.9, 0);
        frames(player, 3, frame -> {
            double near = range * frame / 3;
            double far = range * (frame + 1) / 3;
            int points = (int) Math.clamp(Math.toRadians(angle) * far * 1.6, 5, MOST_POINTS / 2);
            int blades = (int) Math.clamp(Math.round(angle / 15), 3, 12);
            double step = Math.toRadians(angle) / blades;
            for (int i = 0; i < blades; i++) {
                arc(center, forward, right, step * (i + 0.5) - Math.toRadians(angle) / 2, step, Math.max(1, near), 0.45, far, 0.05, color, true, 5);
            }
            for (int i = 0; i <= points; i++) {
                Vector out = turn(forward, right, Math.toRadians(angle) * ((double) i / points - 0.5));
                dot(center.clone().add(out.clone().multiply(Math.max(0.6, near))), center.clone().add(out.multiply(far)), i % 2 == 0 ? color : bright(color), 6);
            }
        });
    }

    /** 정한 자리에 위에서 쏟아지는 빛줄기. */
    public void rain(Location center, double radius, Color color) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int drops = (int) Math.clamp(radius * 3, 6, 20);
        for (int i = 0; i < drops; i++) {
            double angle = random.nextDouble(2 * Math.PI);
            double distance = Math.sqrt(random.nextDouble()) * radius;
            Location ground = center.clone().add(Math.cos(angle) * distance, 0.1, Math.sin(angle) * distance);
            for (int tail = 0; tail < 3; tail++) {
                dot(ground.clone().add(0, 4 + tail * 0.5, 0), ground, tail == 0 ? bright(color) : color, 6 + tail);
            }
        }
    }

    /** 맞은 자리에 X자로 베인 자국. */
    public void cross(Location center, Vector forward, double size, Color color) {
        if (forward.lengthSquared() < 0.001) forward = new Vector(0, 0, 1);
        Vector side = side(forward);
        Vector up = side.clone().crossProduct(forward).normalize();
        for (int line = -1; line <= 1; line += 2) {
            Vector path = side.clone().multiply(line).add(up).normalize().multiply(size);
            Vector across = path.clone().crossProduct(side.clone().crossProduct(up)).normalize();
            Vector zero = new Vector();
            ribbons.draw(center, new Ribbons.Shape(zero, path, across, size * 2.2, 0.32), new Ribbons.Shape(zero, path, across, size * 2.8, 0.01), color, true, 5);
            for (int i = 0; i < 7; i++) {
                Location from = center.clone().add(path.clone().multiply(1 - i / 3.5));
                dot(from, from.clone().subtract(path.clone().multiply(0.6)), i % 2 == 0 ? color : bright(color), 6);
            }
        }
    }

    /** 맞은 자리에서 사방으로 튀는 빛. */
    public void spark(Location center, double size, Color color) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 10; i++) {
            Vector out = new Vector(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
            if (out.lengthSquared() < 0.001) continue;
            dot(center, center.clone().add(out.normalize().multiply(size)), i % 2 == 0 ? color : bright(color), 7);
        }
    }

    /** 몸을 감고 오르는 고리와 두 줄. 버프와 회복에 쓴다. */
    public void aura(Location feet, Color color) {
        hoop(feet.clone().add(0, 0.15, 0), UP, 0.3, 1.1, 14, color, 10);
        double chord = 2 * Math.tan(Math.PI / 10) * 1.03;
        for (int i = 0; i < 10; i++) {
            double turn = 2 * Math.PI * i / 10;
            Vector out = new Vector(Math.cos(turn), 0, Math.sin(turn));
            Vector along = new Vector(-Math.sin(turn), 0, Math.cos(turn));
            ribbons.draw(feet, new Ribbons.Shape(out.clone().multiply(0.9).setY(0.3), along, UP, chord * 0.9, 0.5),
                    new Ribbons.Shape(out.clone().multiply(0.65).setY(2.3), along, UP, chord * 0.65, 0.03), color, true, 10);
        }
        for (int i = 0; i < 16; i++) {
            double angle = i * 0.55 + (i % 2 == 0 ? 0 : Math.PI);
            Location from = feet.clone().add(Math.cos(angle) * 0.8, i * 0.13, Math.sin(angle) * 0.8);
            Location to = feet.clone().add(Math.cos(angle + 1.2) * 0.6, i * 0.13 + 0.7, Math.sin(angle + 1.2) * 0.6);
            dot(from, to, i % 2 == 0 ? color : bright(color), 14);
        }
    }

    /** 힘을 모으는 동안 몸으로 빨려 드는 빛. */
    public void gather(Location center, Color color) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 12; i++) {
            Vector out = new Vector(random.nextGaussian(), random.nextGaussian() * 0.6, random.nextGaussian());
            if (out.lengthSquared() < 0.001) continue;
            dot(center.clone().add(out.normalize().multiply(2)), center, i % 2 == 0 ? color : bright(color), 10);
        }
    }

    /** 움직이는 몸을 따라가며 뒤에 남는 빛. */
    public void follow(Player player, int ticks, Color color) {
        Vector side = right(player).multiply(0.35);
        frames(player, ticks, frame -> {
            Location feet = player.getLocation();
            for (int row = 0; row < 3; row++) {
                Location at = feet.clone().add(0, 0.3 + row * 0.6, 0);
                Vector edge = row % 2 == 0 ? side : side.clone().multiply(-1);
                dot(at.clone().add(edge), at.clone().add(edge.clone().multiply(1.3)), row == 1 ? bright(color) : color, 10);
            }
        });
    }
}
