package org.rpg.rpgMob.effect;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.Arrays;

/**
 * 파티클 하나를 찍는 방법.
 *
 * @param data   빛나는 점(TRAIL)은 색만 담고, 갈 곳은 찍을 때 정한다
 * @param speed  위로 떠오르는 속도. 0이면 그 자리에 찍는다
 * @param dots   한 자리에 찍는 수
 * @param blur   한 자리에서 흩어지는 거리
 * @param flight 빛나는 점이 남아 있는 틱
 */
record Paint(Particle particle, Object data, double speed, int dots, double blur, int flight) {

    private static final Vector UP = new Vector(0, 1, 0);

    /** {@code particle, color, to, size, block, item, rise, dots, blur, flight}를 읽는다. */
    static Paint read(Options options) {
        String name = options.text("particle", Particle.TRAIL.name());
        Particle particle = Arrays.stream(Particle.values()).filter(each -> each.name().equalsIgnoreCase(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("없는 파티클입니다: " + name));
        if (particle == Particle.DUST && options.has("to")) particle = Particle.DUST_COLOR_TRANSITION;
        return new Paint(particle, data(particle, options), options.number("rise", 0, 0, 10), options.whole("dots", 1, 1, 100), options.number("blur", 0, 0, 10),
                options.whole("flight", 10, 1, 200));
    }

    private static Object data(Particle particle, Options options) {
        Class<?> type = particle.getDataType();
        float size = (float) options.number("size", 1.5, 0.01, 4);
        if (type == Void.class) return null;
        if (type == Particle.DustOptions.class) return new Particle.DustOptions(options.color("color", "FFFFFF"), size);
        if (type == Particle.DustTransition.class) return new Particle.DustTransition(options.color("color", "FFFFFF"), options.color("to", "FFFFFF"), size);
        if (type == Particle.Spell.class) return new Particle.Spell(options.color("color", "FFFFFF"), 1);
        if (type == Color.class || type == Particle.Trail.class) return options.color("color", "FFFFFF");
        if (type == BlockData.class) return options.blocks("block", "STONE").getFirst();
        if (type == ItemStack.class) return new ItemStack(options.item("item", "STONE"));
        if (type == Float.class) return size;
        if (type == Integer.class) return 0;
        throw new IllegalArgumentException("쓸 수 없는 파티클입니다: " + particle.name());
    }

    void at(Location place) {
        if (speed > 0 || particle == Particle.TRAIL) toward(place, UP.clone().multiply(speed > 0 ? 1 : 0));
        else place.getWorld().spawnParticle(particle, place, dots, blur, blur, blur, 0, data, true);
    }

    /** 움직이는 파티클은 수를 0으로 보내야 정한 쪽으로 날아간다. */
    void toward(Location place, Vector direction) {
        double power = speed > 0 ? speed : 0.1;
        for (int i = 0; i < dots; i++) {
            Location from = blur > 0 ? place.clone().add(scatter(), scatter(), scatter()) : place;
            if (particle == Particle.TRAIL) {
                Location target = from.clone().add(direction.clone().multiply(power * flight));
                place.getWorld().spawnParticle(particle, from, 1, 0, 0, 0, 0, new Particle.Trail(target, (Color) data, flight), true);
            } else place.getWorld().spawnParticle(particle, from, 0, direction.getX(), direction.getY(), direction.getZ(), power, data, true);
        }
    }

    private double scatter() {
        return (Math.random() * 2 - 1) * blur;
    }
}
