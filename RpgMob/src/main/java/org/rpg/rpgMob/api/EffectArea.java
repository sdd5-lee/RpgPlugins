package org.rpg.rpgMob.api;

import org.bukkit.Location;

/**
 * 이펙트를 그릴 자리. 보스가 때리는 자리와 모양이 같아서, 이펙트가 맞는 범위를 그대로 보여 준다.
 *
 * @param origin 원의 가운데나 부채꼴과 직선의 시작점. yaw가 향하는 쪽이다
 * @param range  반지름이나 길이
 * @param angle  부채꼴의 각도
 * @param width  직선의 너비
 * @param ticks  이펙트에 주어진 시간(틱). 예고라면 때리기까지 남은 시간이고, 정해지지 않았으면 0
 */
public record EffectArea(Shape shape, Location origin, double range, double angle, double width, int ticks) {

    public enum Shape { CONE, CIRCLE, LINE }

    /** 시작점에 붙어 있으면 부채꼴의 각도를 따지지 않는다. */
    private static final double CLOSE = 0.5;

    public EffectArea {
        origin = origin.clone();
        origin.setPitch(0);
    }

    /** 고쳐도 자리는 바뀌지 않는다. */
    @Override
    public Location origin() {
        return origin.clone();
    }

    public static EffectArea circle(Location center, double radius, int ticks) {
        return new EffectArea(Shape.CIRCLE, center, radius, 360, 0, ticks);
    }

    public EffectArea withTicks(int ticks) {
        return new EffectArea(shape, origin, range, angle, width, ticks);
    }

    /** 향하는 쪽으로 {@code forward}, 옆으로 {@code side}만큼 떨어진 자리. */
    public Location at(double forward, double side) {
        double yaw = Math.toRadians(origin.getYaw());
        double x = -Math.sin(yaw);
        double z = Math.cos(yaw);
        return origin.clone().add(x * forward + z * side, 0, z * forward - x * side);
    }

    /** 이 자리 안인지. 위아래는 보지 않는다. */
    public boolean covers(Location location) {
        double yaw = Math.toRadians(origin.getYaw());
        double x = -Math.sin(yaw);
        double z = Math.cos(yaw);
        double dx = location.getX() - origin.getX();
        double dz = location.getZ() - origin.getZ();
        double forward = dx * x + dz * z;
        double side = dx * z - dz * x;
        double distance = Math.hypot(dx, dz);
        return switch (shape) {
            case CIRCLE -> distance <= range;
            case CONE -> distance <= range && (distance < CLOSE || Math.toDegrees(Math.abs(Math.atan2(side, forward))) <= angle / 2);
            case LINE -> forward >= 0 && forward <= range && Math.abs(side) <= width / 2;
        };
    }
}
