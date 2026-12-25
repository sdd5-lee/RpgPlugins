package org.rpg.rpgDungeon.boss;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.rpg.rpgDungeon.content.Step;

/**
 * 바닥에 보여 주고 때리는 자리.
 *
 * @param yaw   부채꼴과 직선이 향하는 쪽
 * @param range 반지름이나 길이
 * @param angle 부채꼴의 각도
 * @param width 직선의 너비
 */
public record Zone(Step.Shape shape, Location origin, float yaw, double range, double angle, double width) {

    /** 뛰어올라서 피할 수 없게 위아래는 넉넉히 본다. */
    private static final double HEIGHT = 4;
    private static final double GAP = 0.6;
    private static final double PARTICLE_HEIGHT = 0.15;

    public static Zone circle(Location origin, double radius) {
        return new Zone(Step.Shape.CIRCLE, origin, 0, radius, 360, 0);
    }

    public boolean contains(Location location) {
        if (!location.getWorld().equals(origin.getWorld()) || Math.abs(location.getY() - origin.getY()) > HEIGHT) return false;
        double dx = location.getX() - origin.getX();
        double dz = location.getZ() - origin.getZ();
        double forward = dx * directionX() + dz * directionZ();
        double side = dx * directionZ() - dz * directionX();
        double distance = Math.hypot(dx, dz);
        return switch (shape) {
            case CIRCLE -> distance <= range;
            case CONE -> distance <= range && (distance < 0.5 || Math.toDegrees(Math.abs(Math.atan2(side, forward))) <= angle / 2);
            case LINE -> forward >= 0 && forward <= range && Math.abs(side) <= width / 2;
        };
    }

    private double directionX() {
        return -Math.sin(Math.toRadians(yaw));
    }

    private double directionZ() {
        return Math.cos(Math.toRadians(yaw));
    }

    /**
     * 테두리와, 때릴 시간이 가까울수록 커지는 안쪽 선을 그린다.
     *
     * @param progress 0에서 1까지
     */
    public void draw(Color color, double progress) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.2f);
        outline(range, width, dust);
        if (progress > 0.1 && progress < 1) outline(range * progress, shape == Step.Shape.LINE ? width : 0, dust);
    }

    private void outline(double length, double lineWidth, Particle.DustOptions dust) {
        if (shape == Step.Shape.LINE) {
            for (double forward = 0; forward <= length; forward += GAP) {
                spawn(forward, lineWidth / 2, dust);
                spawn(forward, -lineWidth / 2, dust);
            }
            for (double side = -lineWidth / 2; side <= lineWidth / 2; side += GAP) spawn(length, side, dust);
            return;
        }
        double half = shape == Step.Shape.CONE ? Math.toRadians(angle / 2) : Math.PI;
        double step = Math.max(0.05, GAP / Math.max(length, 0.5));
        for (double at = -half; at <= half; at += step) spawn(Math.cos(at) * length, Math.sin(at) * length, dust);
        if (shape == Step.Shape.CIRCLE || angle >= 360) return;
        for (double distance = 0; distance <= length; distance += GAP) {
            spawn(Math.cos(half) * distance, Math.sin(half) * distance, dust);
            spawn(Math.cos(half) * distance, -Math.sin(half) * distance, dust);
        }
    }

    private void spawn(double forward, double side, Particle.DustOptions dust) {
        double x = origin.getX() + directionX() * forward + directionZ() * side;
        double z = origin.getZ() + directionZ() * forward - directionX() * side;
        origin.getWorld().spawnParticle(Particle.DUST, x, origin.getY() + PARTICLE_HEIGHT, z, 1, 0, 0, 0, 0, dust, true);
    }
}
