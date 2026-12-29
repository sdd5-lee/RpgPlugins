package org.rpg.rpgSkill.combat;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.rpg.rpgSkill.cast.Targets;
import org.rpg.rpgSkill.player.Settings;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 좌클릭으로 나가는 기본 공격. 활은 화살을, 지팡이는 마법 구슬을 쏘고 나머지 무기는 바닐라처럼 때린다. */
public final class BasicAttacks {

    private static final double ARROW_SPEED = 3;
    /** 구슬이 1틱에 날아가는 칸. */
    private static final double BOLT_SPEED = 1.6;
    /** 조준이 조금 빗나가도 맞은 것으로 보는 두께. */
    private static final double BOLT_SIZE = 0.45;
    /** 조금 일찍 누른 것은 버리지 않고 때가 되면 쏜다(틱). */
    private static final int EARLY = 6;

    private enum Style { MELEE, ARROW, BOLT }

    private static final class Bolt {
        private final Player shooter;
        private final Location at;
        private final Vector direction;
        private final DamageKind kind;
        private double left;

        private Bolt(Player shooter, Location at, DamageKind kind, double left) {
            this.shooter = shooter;
            this.at = at;
            this.direction = at.getDirection();
            this.kind = kind;
            this.left = left;
        }
    }

    private final Plugin plugin;
    private final RpgStatApi stats;
    private final SkillService service;
    /** 다음에 쏠 수 있는 시각(틱). */
    private final Map<UUID, Integer> ready = new HashMap<>();
    private final Map<UUID, Integer> queued = new HashMap<>();
    private final List<Bolt> bolts = new ArrayList<>();
    private int clock;

    public BasicAttacks(Plugin plugin, RpgStatApi stats, SkillService service) {
        this.plugin = plugin;
        this.stats = stats;
        this.service = service;
    }

    public void forget(Player player) {
        ready.remove(player.getUniqueId());
        queued.remove(player.getUniqueId());
    }

    private Style styleOf(ItemStack item) {
        String type = service.weaponType(item);
        Settings settings = service.settings();
        if (type == null) return Style.MELEE;
        return settings.arrowWeapons.contains(type) ? Style.ARROW : settings.boltWeapons.contains(type) ? Style.BOLT : Style.MELEE;
    }

    public boolean isRanged(Player player) {
        return styleOf(player.getInventory().getItemInMainHand()) != Style.MELEE;
    }

    /** 좌클릭 한 번. */
    public void swing(Player player) {
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return;
        ItemStack weapon = player.getInventory().getItemInMainHand();
        Style style = styleOf(weapon);
        if (style == Style.MELEE || !stats.canAttack(player)) return;
        int wait = ready.getOrDefault(player.getUniqueId(), 0) - clock;
        if (wait > 0) {
            if (wait <= EARLY) queued.put(player.getUniqueId(), clock + wait);
            return;
        }
        ready.put(player.getUniqueId(), clock + interval(player, style));
        if (style == Style.ARROW) shootArrow(player, weapon);
        else shootBolt(player, weapon);
    }

    /** 다음 공격까지의 틱. 활은 공격 속도가 따로 없어 설정의 값에 공격 속도 스탯을 곱한다. */
    private int interval(Player player, Style style) {
        double perSecond;
        AttributeInstance speed = player.getAttribute(Attribute.ATTACK_SPEED);
        if (style == Style.ARROW || speed == null) {
            perSecond = service.settings().arrowsPerSecond * (1 + stats.getStats(player).get(DetailStat.ATTACK_SPEED) / 100);
        } else {
            perSecond = speed.getValue();
        }
        return (int) Math.clamp(Math.round(20 / Math.max(0.1, perSecond)), 2, 200);
    }

    /** 1틱마다 부른다. */
    public void tick() {
        clock++;
        for (Map.Entry<UUID, Integer> entry : List.copyOf(queued.entrySet())) {
            if (entry.getValue() > clock) continue;
            queued.remove(entry.getKey());
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) swing(player);
        }
        bolts.removeIf(this::fly);
    }

    // ==========================================
    // 활
    // ==========================================

    /** 끝까지 당겨 쏜 것과 같다. 화살은 줄지 않는다. */
    private void shootArrow(Player player, ItemStack bow) {
        Arrow arrow = player.launchProjectile(Arrow.class, player.getEyeLocation().getDirection().multiply(ARROW_SPEED));
        if (!arrow.isValid()) return; // 다른 플러그인이 쏘는 것을 막았다
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setCritical(true);
        // 활의 공격력, 인챈트, 고유 효과가 당겨서 쏜 화살과 똑같이 붙게 한다
        EntityShootBowEvent event = new EntityShootBowEvent(player, bow, null, arrow, EquipmentSlot.HAND, 1, false);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            arrow.remove();
            return;
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 1, 1.1f);
    }

    // ==========================================
    // 지팡이
    // ==========================================

    private void shootBolt(Player player, ItemStack weapon) {
        Location from = player.getEyeLocation();
        bolts.add(new Bolt(player, from, service.damageKind(weapon), service.settings().boltRange));
        player.getWorld().playSound(from, Sound.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 0.5f, 1.8f);
    }

    /** 구슬을 1틱만큼 옮긴다. 맞았거나 다 날아갔으면 true. */
    private boolean fly(Bolt bolt) {
        Player shooter = bolt.shooter;
        if (!shooter.isOnline() || shooter.isDead() || !shooter.getWorld().equals(bolt.at.getWorld())) return true;
        double step = Math.min(BOLT_SPEED, bolt.left);
        RayTraceResult hit = bolt.at.getWorld().rayTrace(bolt.at, bolt.direction, step, FluidCollisionMode.NEVER, true, BOLT_SIZE,
                entity -> entity instanceof LivingEntity living && Targets.isEnemy(living));
        double moved = hit == null ? step : hit.getHitPosition().distance(bolt.at.toVector());
        for (double distance = 0; distance < moved; distance += 0.4) trail(bolt.at.clone().add(bolt.direction.clone().multiply(distance)));
        bolt.at.add(bolt.direction.clone().multiply(step));
        bolt.left -= step;
        if (hit == null) return bolt.left <= 0;
        Location point = hit.getHitPosition().toLocation(bolt.at.getWorld());
        point.getWorld().spawnParticle(Particle.ENCHANTED_HIT, point, 14, 0.2, 0.2, 0.2, 0.25);
        point.getWorld().playSound(point, Sound.BLOCK_AMETHYST_BLOCK_BREAK, SoundCategory.PLAYERS, 0.8f, 1.5f);
        if (hit.getHitEntity() instanceof LivingEntity victim) stats.dealDamage(shooter, victim, DamageRequest.basic(bolt.kind, 1));
        return true;
    }

    private static void trail(Location at) {
        at.getWorld().spawnParticle(Particle.END_ROD, at, 1, 0.02, 0.02, 0.02, 0);
        at.getWorld().spawnParticle(Particle.WITCH, at, 1, 0.05, 0.05, 0.05, 0);
    }
}
