package org.rpg.rpgMob.skill;

import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;

/** 몬스터 스킬의 부품. 피해와 효과는 모두 RpgStat의 공식을 따른다. 유저만 맞는다. */
public final class MobActions {

    /** 표시를 다시 그리는 간격(틱). */
    private static final int STEP = 5;
    private static final int RING_POINTS = 24;
    /** 공중에 있던 대상이라도 이만큼 아래까지 땅을 찾는다. */
    private static final int GROUND_SEARCH = 8;
    private static final double HEIGHT = 2.5;

    /**
     * 걸 효과.
     *
     * @param id    없으면 null
     * @param ticks 0이면 효과의 기본 시간
     */
    public record Buff(String id, int tier, int ticks) {
    }

    /**
     * 땅에서 솟는 공격.
     *
     * @param warn   터지기 전에 보여 주는 시간(틱)
     * @param damage 공격력에 곱하는 값
     * @param linger 웅덩이가 남는 시간(틱). 0이면 남지 않는다
     */
    public record Burst(double radius, int warn, double damage, DamageKind kind, Buff buff, int linger, Color color) {

        public Burst {
            if (!(radius > 0) || radius > 32) throw new IllegalArgumentException("radius는 0보다 크고 32 이하여야 합니다: " + radius);
            if (warn < 0 || linger < 0 || damage < 0) throw new IllegalArgumentException("warn, linger, damage는 0 이상이어야 합니다");
        }
    }

    private final Plugin plugin;
    private final RpgStatApi stats;
    private final Logger logger;
    private final Set<String> warned = new HashSet<>();

    public MobActions(Plugin plugin, RpgStatApi stats) {
        this.plugin = plugin;
        this.stats = stats;
        this.logger = plugin.getLogger();
    }

    /** 침묵이나 기절에 걸렸으면 false. */
    public boolean canCast(LivingEntity caster) {
        return !caster.isDead() && stats.canUseSkill(caster);
    }

    public void damage(LivingEntity caster, List<LivingEntity> targets, DamageKind kind, double coefficient) {
        for (LivingEntity target : targets) {
            if (isTarget(target)) stats.dealDamage(caster, target, DamageRequest.skill(kind, coefficient));
        }
    }

    public void buff(LivingEntity caster, List<LivingEntity> targets, Buff buff) {
        if (buff.id() == null) return;
        for (LivingEntity target : targets) {
            if (target.isDead()) continue;
            try {
                stats.applyBuff(target, buff.id(), buff.tier(), buff.ticks(), caster);
            } catch (IllegalArgumentException e) {
                if (warned.add(buff.id())) logger.warning("몬스터 스킬의 효과를 걸지 못했습니다: " + e.getMessage());
            }
        }
    }

    public void heal(LivingEntity caster, double percent) {
        AttributeInstance health = caster.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) stats.heal(caster, health.getValue() * percent / 100);
    }

    /** 자리는 부른 순간에 정해진다. 그 뒤에 피하면 맞지 않는다. 시전자가 죽으면 바로 사라진다. */
    public void burst(LivingEntity caster, Location target, Burst burst) {
        Location center = ground(target);
        center.getWorld().playSound(center, Sound.BLOCK_FIRE_AMBIENT, SoundCategory.HOSTILE, 1.2f, 0.6f);
        new BukkitRunnable() {
            private int age;
            private boolean exploded;

            @Override
            public void run() {
                if (caster.isDead() || !caster.isValid()) {
                    cancel();
                    return;
                }
                ring(center, burst);
                if (!exploded && age >= burst.warn()) {
                    exploded = true;
                    explode(caster, center, burst);
                } else if (exploded && age % (2 * STEP) == 0) {
                    buff(caster, victims(center, burst.radius()), burst.buff());
                }
                if (age >= burst.warn() + burst.linger()) cancel();
                age += STEP;
            }
        }.runTaskTimer(plugin, 0, STEP);
    }

    private void explode(LivingEntity caster, Location center, Burst burst) {
        List<LivingEntity> victims = victims(center, burst.radius());
        damage(caster, victims, burst.kind(), burst.damage());
        buff(caster, victims, burst.buff());
        World world = center.getWorld();
        double spread = burst.radius() / 2;
        world.spawnParticle(Particle.DUST, center.clone().add(0, 1, 0), 80, spread, 0.8, spread, 0, new Particle.DustOptions(burst.color(), 2f));
        world.playSound(center, Sound.ENTITY_BLAZE_SHOOT, SoundCategory.HOSTILE, 1.2f, 0.7f);
    }

    private static void ring(Location center, Burst burst) {
        Particle.DustOptions dust = new Particle.DustOptions(burst.color(), 1.3f);
        for (int i = 0; i < RING_POINTS; i++) {
            double angle = 2 * Math.PI * i / RING_POINTS;
            Location point = center.clone().add(Math.cos(angle) * burst.radius(), 0.15, Math.sin(angle) * burst.radius());
            center.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
        }
    }

    private static Location ground(Location target) {
        Location from = target.clone().add(0, 0.5, 0);
        RayTraceResult hit = target.getWorld().rayTraceBlocks(from, new Vector(0, -1, 0), GROUND_SEARCH, FluidCollisionMode.NEVER, true);
        return hit == null ? target.clone() : hit.getHitPosition().toLocation(target.getWorld());
    }

    private static List<LivingEntity> victims(Location center, double radius) {
        return center.getWorld().getNearbyEntities(center, radius, HEIGHT, radius).stream()
                .filter(MobActions::isTarget)
                .map(LivingEntity.class::cast)
                .filter(entity -> {
                    double x = entity.getLocation().getX() - center.getX();
                    double z = entity.getLocation().getZ() - center.getZ();
                    return x * x + z * z <= radius * radius;
                }).toList();
    }

    private static boolean isTarget(Entity entity) {
        return entity instanceof Player player && !player.isDead()
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }
}
