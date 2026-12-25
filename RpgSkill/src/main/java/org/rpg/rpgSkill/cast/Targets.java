package org.rpg.rpgSkill.cast;

import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** 스킬에 맞을 적과 도움을 받을 동료를 찾는다. */
public final class Targets {

    /** 조준이 조금 빗나가도 맞은 것으로 보는 두께. */
    private static final double AIM_SIZE = 0.5;
    /** 조준한 곳에 아무도 없을 때 대신 찾는 부채꼴의 각도. */
    private static final double AIM_ASSIST_ANGLE = 24;
    private static final double GROUND_SEARCH = 12;

    private BiPredicate<Player, Player> allyCheck;

    /** null이면 모든 유저가 동료다. */
    public void setAllyCheck(BiPredicate<Player, Player> check) {
        allyCheck = check;
    }

    public boolean isAlly(Player player, Player other) {
        return player.equals(other) || allyCheck == null || allyCheck.test(player, other);
    }

    /** 유저끼리는 싸우지 않으므로 유저는 적이 아니다. 주민과 길들인 동물도 때리지 않는다. */
    public static boolean isEnemy(LivingEntity entity) {
        return isEnemyKind(entity) && entity.isValid() && !entity.isDead() && !entity.isInvulnerable();
    }

    /** 이미 죽은 적도 확인할 수 있다. */
    public static boolean isEnemyKind(LivingEntity entity) {
        if (entity instanceof Player || entity instanceof ArmorStand || entity instanceof AbstractVillager) return false;
        return !(entity instanceof Tameable tameable) || !tameable.isTamed();
    }

    private static boolean isStanding(Player player) {
        return player.isOnline() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR;
    }

    /** 바라보는 적. 정확히 겨누지 않았으면 시선에 가까운 적을 고른다. 없으면 null. */
    public LivingEntity aimedEnemy(Player caster, double range) {
        LivingEntity exact = aimed(caster, range, Targets::isEnemy);
        if (exact != null) return exact;
        List<LivingEntity> near = cone(caster, range, AIM_ASSIST_ANGLE, true);
        return near.isEmpty() ? null : near.getFirst();
    }

    /** 바라보는 동료. 없으면 자신. */
    public Player aimedAlly(Player caster, double range) {
        LivingEntity aimed = aimed(caster, range, entity -> entity instanceof Player other && isStanding(other)
                && !other.equals(caster) && isAlly(caster, other));
        return aimed instanceof Player player ? player : caster;
    }

    private static LivingEntity aimed(Player caster, double range, Predicate<LivingEntity> filter) {
        Location eye = caster.getEyeLocation();
        RayTraceResult result = caster.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true, AIM_SIZE,
                entity -> entity instanceof LivingEntity living && !living.equals(caster) && filter.test(living));
        return result != null && result.getHitEntity() instanceof LivingEntity living ? living : null;
    }

    /** 바라보는 자리의 바닥. */
    public Location aimedGround(Player caster, double range) {
        LivingEntity enemy = aimed(caster, range, Targets::isEnemy);
        if (enemy != null) return enemy.getLocation();
        Location eye = caster.getEyeLocation();
        Vector direction = eye.getDirection();
        World world = caster.getWorld();
        RayTraceResult wall = world.rayTraceBlocks(eye, direction, range, FluidCollisionMode.NEVER, true);
        // 벽 속에서 바닥을 찾지 않도록 조금 앞에서 멈춘다
        Location point = wall == null ? eye.clone().add(direction.clone().multiply(range))
                : wall.getHitPosition().subtract(direction.clone().multiply(0.3)).toLocation(world);
        RayTraceResult floor = world.rayTraceBlocks(point, new Vector(0, -1, 0), GROUND_SEARCH, FluidCollisionMode.NEVER, true);
        return floor == null ? point : floor.getHitPosition().toLocation(world);
    }

    /** 가운데에서 가까운 순서. */
    public List<LivingEntity> circle(Location center, double radius) {
        List<LivingEntity> found = new ArrayList<>();
        for (LivingEntity entity : nearby(center, radius)) {
            if (isEnemy(entity) && horizontalDistance(center, entity) <= radius + entity.getWidth() / 2) found.add(entity);
        }
        found.sort(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(center)));
        return found;
    }

    /** 앞쪽 부채꼴. 벽 뒤의 적은 빼고, 시선에 가까운 순서로 돌려준다(byAngle이 false면 거리 순서). */
    public List<LivingEntity> cone(Player caster, double range, double angle, boolean byAngle) {
        Location eye = caster.getEyeLocation();
        Vector direction = eye.getDirection();
        double limit = Math.toRadians(angle / 2);
        List<LivingEntity> found = new ArrayList<>();
        for (LivingEntity entity : nearby(eye, range)) {
            if (!isEnemy(entity)) continue;
            Vector to = center(entity).toVector().subtract(eye.toVector());
            if (to.length() > range + entity.getWidth() / 2) continue;
            // 바로 앞에 붙은 큰 적은 가운데가 시선에서 벗어나도 맞는다
            boolean touching = to.length() < 1 + entity.getWidth() / 2;
            if ((touching || to.angle(direction) <= limit) && caster.hasLineOfSight(entity)) found.add(entity);
        }
        found.sort(byAngle
                ? Comparator.comparingDouble(entity -> center(entity).toVector().subtract(eye.toVector()).angle(direction))
                : Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(eye)));
        return found;
    }

    /** 앞으로 뻗는 띠. 가까운 순서. */
    public List<LivingEntity> line(Player caster, Location from, Vector direction, double range, double halfWidth) {
        Vector axis = direction.clone().normalize();
        List<LivingEntity> found = new ArrayList<>();
        for (LivingEntity entity : nearby(from, range)) {
            if (!isEnemy(entity) || !caster.hasLineOfSight(entity)) continue;
            Vector to = center(entity).toVector().subtract(from.toVector());
            double along = to.dot(axis);
            if (along < -entity.getWidth() || along > range + entity.getWidth() / 2) continue;
            double aside = to.subtract(axis.clone().multiply(along)).length();
            // 키가 큰 적은 발이나 머리에 스쳐도 맞는다
            if (aside <= halfWidth + Math.max(entity.getWidth(), entity.getHeight()) / 2) found.add(entity);
        }
        found.sort(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(from)));
        return found;
    }

    /** 자신을 포함한 동료. 가까운 순서. */
    public List<Player> allies(Player caster, Location center, double radius) {
        List<Player> found = new ArrayList<>();
        for (LivingEntity entity : nearby(center, radius)) {
            if (entity instanceof Player player && isStanding(player) && isAlly(caster, player)
                    && player.getLocation().distance(center) <= radius) found.add(player);
        }
        found.sort(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(center)));
        return found;
    }

    /** 동료인지와 상관없이 주변의 모든 유저. */
    public List<Player> players(Location center, double radius) {
        List<Player> found = new ArrayList<>();
        for (LivingEntity entity : nearby(center, radius)) {
            if (entity instanceof Player player && isStanding(player) && player.getLocation().distance(center) <= radius) found.add(player);
        }
        return found;
    }

    /** 남은 체력의 비율이 가장 낮은 동료. 자신도 들어간다. */
    public Player weakestAlly(Player caster, double radius) {
        return allies(caster, caster.getLocation(), radius).stream()
                .min(Comparator.comparingDouble(Targets::healthRatio)).orElse(caster);
    }

    public static double healthRatio(LivingEntity entity) {
        AttributeInstance max = entity.getAttribute(Attribute.MAX_HEALTH);
        return max == null || max.getValue() <= 0 ? 1 : entity.getHealth() / max.getValue();
    }

    static Location center(LivingEntity entity) {
        return entity.getLocation().add(0, entity.getHeight() / 2, 0);
    }

    private static double horizontalDistance(Location center, LivingEntity entity) {
        Location at = entity.getLocation();
        return Math.hypot(at.getX() - center.getX(), at.getZ() - center.getZ());
    }

    private static List<LivingEntity> nearby(Location center, double radius) {
        List<LivingEntity> found = new ArrayList<>();
        double reach = radius + 1;
        for (var entity : center.getWorld().getNearbyEntities(center, reach, reach, reach)) {
            if (entity instanceof LivingEntity living) found.add(living);
        }
        return found;
    }
}
