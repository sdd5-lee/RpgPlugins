package org.rpg.rpgDungeon.listener;

import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.rpg.rpgDungeon.run.Arena;
import org.rpg.rpgDungeon.run.Arenas;
import org.rpg.rpgDungeon.run.Member;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Runs;
import org.rpg.rpgDungeon.run.Stage;
import org.rpg.rpgStat.api.RpgDamageEvent;
import org.rpg.rpgStat.api.RpgHealEvent;

import java.util.Set;

/**
 * 던전과 소환한 보스의 피해. RpgStat이 HIGHEST에서 수치를 정하고, 여기서는 그 바로 뒤에 체력 막기와 쓰러짐을 본다.
 * RpgStat에 의존하므로 같은 순위에서도 늘 나중에 불린다.
 */
@SuppressWarnings("deprecation") // RpgStat이 정한 피해를 바꾸는 다른 방법이 없어 DamageModifier를 쓴다
public final class BattleListener implements Listener {

    /** 보스와 부하에게 들어가지 않는 피해. 벽이나 물로 쉽게 잡는 것을 막는다. */
    private static final Set<DamageCause> ENVIRONMENT = Set.of(DamageCause.FALL, DamageCause.SUFFOCATION, DamageCause.DROWNING, DamageCause.FIRE,
            DamageCause.FIRE_TICK, DamageCause.LAVA, DamageCause.HOT_FLOOR, DamageCause.CAMPFIRE, DamageCause.CONTACT, DamageCause.FREEZE,
            DamageCause.CRAMMING, DamageCause.LIGHTNING, DamageCause.FLY_INTO_WALL, DamageCause.VOID, DamageCause.DRYOUT);

    private final Arenas arenas;
    private final Runs runs;

    public BattleListener(Arenas arenas) {
        this.arenas = arenas;
        this.runs = arenas.runs();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEnvironment(EntityDamageEvent event) {
        if (ENVIRONMENT.contains(event.getCause()) && !(event.getEntity() instanceof Player) && arenas.ofMob(event.getEntity()) != null) event.setCancelled(true);
    }

    // ==========================================
    // RpgStat이 수치를 정하는 중
    // ==========================================

    @EventHandler(ignoreCancelled = true)
    public void onRpgDamage(RpgDamageEvent event) {
        Arena arena = arenas.ofMob(event.getVictim());
        if (event.getAttacker() instanceof Player player) {
            // 소환한 보스를 보스가 갈 수 없는 먼 곳에서 잡지 못하게 한다
            if (!arenas.canAct(player) || arena != null && !arena.contains(player.getLocation())) {
                event.setCancelled(true);
                return;
            }
        } else if (event.isBasicAttack()) {
            Arena home = arenas.ofMob(event.getAttacker());
            if (home != null && home.stage() != null && home.stage().blocksBasicAttack(event.getAttacker())) {
                event.setCancelled(true);
                return;
            }
        }
        if (arena != null && arena.stage() != null) event.setMultiplier(event.getMultiplier() * arena.stage().damageTaken(event.getVictim()));
    }

    // ==========================================
    // 수치가 정해진 뒤
    // ==========================================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getCause() == DamageCause.KILL) return; // 관리자의 /kill
        if (event.getEntity() instanceof Player player) protect(event, player);
        else if (event.getEntity() instanceof LivingEntity victim) limit(event, victim);
    }

    /** 죽을 피해면 죽는 대신 쓰러진다. */
    private void protect(EntityDamageEvent event, Player player) {
        Run run = runs.of(player);
        if (run == null) return;
        Member member = run.member(player);
        if (run.state() != Run.State.PLAYING || member.state() != Member.State.ALIVE) {
            event.setCancelled(true); // 준비하는 동안과 쓰러져 있는 동안에는 다치지 않는다
            return;
        }
        if (event.getFinalDamage() < player.getHealth()) return;
        event.setCancelled(true);
        member.addTaken(player.getHealth());
        run.knockDown(player, describe(run, event));
    }

    private static String describe(Run run, EntityDamageEvent event) {
        Stage stage = run.stage();
        if (stage != null && stage.striking() != null) return stage.striking() + "에 맞았습니다.";
        Entity attacker = event.getDamageSource().getCausingEntity();
        if (attacker != null) return (attacker.getCustomName() != null ? attacker.getCustomName() : attacker.getName()) + "§f에게 맞았습니다.";
        return switch (event.getCause()) {
            case FIRE, FIRE_TICK, LAVA, HOT_FLOOR, CAMPFIRE -> "불에 탔습니다.";
            case POISON, WITHER, MAGIC -> "독이나 저주를 견디지 못했습니다.";
            case VOID -> "아래로 떨어졌습니다.";
            default -> "주변의 위험에 휩쓸렸습니다.";
        };
    }

    /** 기믹을 할 때까지 보스의 체력이 정한 선 아래로 내려가지 않는다. */
    private void limit(EntityDamageEvent event, LivingEntity victim) {
        Arena arena = arenas.ofMob(victim);
        if (arena == null || arena.stage() == null) return;
        double damage = event.getFinalDamage();
        double allowed = arena.stage().limitDamage(victim, damage);
        if (allowed >= damage) return;
        if (allowed <= 0) {
            event.setCancelled(true);
            victim.getWorld().spawnParticle(Particle.ENCHANTED_HIT, victim.getLocation().add(0, victim.getHeight() / 2, 0), 6, 0.6, 0.6, 0.6, 0.1);
            victim.getWorld().playSound(victim.getLocation(), Sound.ITEM_SHIELD_BLOCK, 0.5f, 0.8f);
        } else {
            event.setDamage(DamageModifier.BASE, event.getDamage(DamageModifier.BASE) - (damage - allowed));
        }
    }

    // ==========================================
    // 기여
    // ==========================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageDone(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim)) return;
        double damage = Math.min(event.getFinalDamage(), victim.getHealth());
        if (victim instanceof Player player) {
            Run run = playing(player);
            if (run != null) run.member(player).addTaken(damage);
        } else if (event.getDamageSource().getCausingEntity() instanceof Player player) {
            Run run = playing(player);
            if (run != null && run.isMob(victim)) run.member(player).addDealt(damage);
        }
    }

    /** 보호막이 막은 피해도 회복으로 센다. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onHeal(RpgHealEvent event) {
        if (!(event.getHealer() instanceof Player healer) || !(event.getTarget() instanceof Player target)) return;
        Run run = playing(healer);
        if (run != null && run.member(target) != null) run.member(healer).addHealed(event.getAmount());
    }

    /** 도전 중이 아니면 null. */
    private Run playing(Player player) {
        Run run = runs.of(player);
        return run != null && run.state() == Run.State.PLAYING ? run : null;
    }

    // ==========================================
    // 몬스터
    // ==========================================

    /** 쓰러졌거나 관전하는 사람은 노리지 않는다. */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getTarget() instanceof Player player)) return;
        Run run = runs.of(player);
        if (run != null && run.member(player).state() != Member.State.ALIVE) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        Arena arena = arenas.ofMob(event.getEntity());
        if (arena == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        arena.died(event.getEntity());
    }
}
