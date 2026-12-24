package org.rpg.rpgStat.listener;

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;
import org.rpg.rpgStat.api.RpgDamageEvent;
import org.rpg.rpgStat.api.StatSnapshot;
import org.rpg.rpgStat.buff.BuffDefinition;
import org.rpg.rpgStat.core.DamageFormula;
import org.rpg.rpgStat.core.Settings;
import org.rpg.rpgStat.core.StatService;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 모든 피해를 한곳에서 계산한다.
 * HIGHEST에서 수치를 정하고, 취소되지 않은 것이 확인된 MONITOR에서 흡혈 같은 뒷일을 처리한다.
 */
@SuppressWarnings("deprecation") // 바닐라 방어구 감소를 끄는 다른 방법이 없어 DamageModifier를 쓴다
public final class DamageListener implements Listener {

    /** 공격자의 스탯과 공격 계수. */
    private record Attack(LivingEntity attacker, StatSnapshot stats, double attack, boolean canCrit,
                          boolean triggerEffects, boolean ignoreDefense) {
    }

    /** 쏜 순간의 스탯과 당긴 정도. 쏜 뒤에 무기를 바꿔도 피해가 바뀌지 않는다. */
    private record Shot(StatSnapshot stats, double force) {
    }

    private record Result(LivingEntity attacker, double damage, double shielded, boolean critical, boolean triggerEffects,
                          StatService.PendingDamage pending) {
    }

    /** Paper에만 있는 값이라 이름으로 찾는다. Spigot에서는 null. */
    private static final DamageModifier INVULNERABILITY = Arrays.stream(DamageModifier.values())
            .filter(modifier -> modifier.name().equals("INVULNERABILITY_REDUCTION")).findFirst().orElse(null);

    private final JavaPlugin plugin;
    private final StatService service;
    private final Settings settings;
    private final VanillaEquipment equipment;
    private final Map<UUID, Shot> shots = new HashMap<>();
    /** HIGHEST와 MONITOR 사이에만 쓴다. 그사이 취소되면 이벤트와 함께 사라진다. */
    private final Map<EntityDamageEvent, Result> results = new WeakHashMap<>();

    public DamageListener(JavaPlugin plugin, StatService service, VanillaEquipment equipment) {
        this.plugin = plugin;
        this.service = service;
        this.settings = service.settings();
        this.equipment = equipment;
    }

    // ==========================================
    // 행동 제한
    // ==========================================

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onRestrictedAttack(EntityDamageByEntityEvent event) {
        // 이미 걸어 둔 지속 피해는 건 대상이 기절해도 계속 들어간다
        if (event.getEntity() instanceof LivingEntity victim && service.pendingFor(victim) != null) return;
        if (event.getDamager() instanceof LivingEntity attacker && !service.canAttack(attacker)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onRestrictedShoot(EntityShootBowEvent event) {
        if (!service.canAttack(event.getEntity())) event.setCancelled(true);
    }

    // ==========================================
    // 투사체
    // ==========================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Player player && service.hasOwnStats(player)) {
            equipment.refresh(player);
            // 활은 onShoot가 당긴 정도까지 넣어 덮어쓴다
            shots.putIfAbsent(event.getEntity().getUniqueId(), new Shot(service.getStats(player), 1));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !service.hasOwnStats(player)) return;
        equipment.refresh(player);
        StatSnapshot stats = service.statsWith(player, equipment.bowModifiers(event.getBow()));
        shots.put(event.getProjectile().getUniqueId(), new Shot(stats, Math.clamp(event.getForce(), 0, 1)));
    }

    @EventHandler
    public void onRemove(EntityRemoveEvent event) {
        shots.remove(event.getEntity().getUniqueId());
        if (event.getEntity() instanceof LivingEntity living && !(living instanceof Player)) service.forget(living);
    }

    // ==========================================
    // 피해 계산
    // ==========================================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim) || victim instanceof ArmorStand) return;
        if (event.getCause() == DamageCause.KILL || event.getCause() == DamageCause.SUICIDE) return;

        StatService.PendingDamage pending = service.pendingFor(victim);
        if (pending == null && event.getDamage() <= 0) return; // 눈덩이처럼 피해가 없는 공격

        if (victim instanceof Player player && service.hasOwnStats(player)) equipment.refresh(player);
        Attack attack = pending != null ? fromRequest(pending) : fromEvent(event);
        if (attack == null || attack.attacker() == null && pending == null) {
            if (service.isManaged(victim)) scaleEnvironment(event, victim);
            return;
        }
        boolean attackerManaged = attack.attacker() == null || service.isManaged(attack.attacker());
        if (!attackerManaged && !service.isManaged(victim)) return; // 바닐라 몬스터끼리는 바닐라 그대로
        fight(event, victim, attack, pending);
    }

    private Attack fromRequest(StatService.PendingDamage pending) {
        DamageRequest request = pending.request;
        // 건 대상이 접속을 끊은 지속 피해는 맞는 대상의 레벨로 계산한다
        StatSnapshot stats = service.getStats(pending.attacker != null ? pending.attacker : pending.victim);
        double base = request.fixedAttack() >= 0 ? request.fixedAttack() : stats.get(DetailStat.ATTACK) * potionMultiplier(pending.attacker);
        return new Attack(pending.attacker, stats, base * request.coefficient(), request.canCrit(),
                request.triggerEffects(), request.ignoreDefense());
    }

    /** 스탯으로 계산할 공격이 아니면 null. */
    private Attack fromEvent(EntityDamageEvent event) {
        if (!(event instanceof EntityDamageByEntityEvent byEntity)) return null;

        LivingEntity attacker;
        double coefficient = 1;
        StatSnapshot stats = null;
        if (byEntity.getDamager() instanceof Projectile projectile) {
            if (event.getCause() != DamageCause.PROJECTILE || !(projectile.getShooter() instanceof LivingEntity shooter)) return null;
            attacker = shooter;
            Shot shot = shots.get(projectile.getUniqueId());
            if (shot != null) {
                stats = shot.stats();
                coefficient = shot.force();
            }
        } else if (byEntity.getDamager() instanceof LivingEntity living) {
            attacker = living;
            boolean player = living instanceof Player;
            switch (event.getCause()) {
                case ENTITY_ATTACK -> {
                    if (living instanceof Player own && service.hasOwnStats(own)) {
                        equipment.refresh(own);
                        // 제곱으로 줄여서, 빠르게 연타해도 제대로 휘두르는 것보다 강해지지 않는다
                        coefficient = own.getAttackCooldown() * own.getAttackCooldown();
                    }
                }
                case ENTITY_SWEEP_ATTACK -> coefficient = settings.sweep;
                case ENTITY_EXPLOSION -> {
                    if (player) return null;
                }
                default -> {
                    return null; // 가시, 마법 등
                }
            }
        } else {
            return null;
        }

        if (stats == null) stats = service.getStats(attacker);
        double base = service.hasOwnStats(attacker)
                ? stats.get(DetailStat.ATTACK) * potionMultiplier(attacker)
                // 스탯이 없는 바닐라 몬스터는 자기 피해를 공격력으로 바꾼다. 힘 포션은 이미 들어 있다
                : event.getDamage() * settings.vanillaMobAttack + stats.get(DetailStat.ATTACK);
        return new Attack(attacker, stats, base * coefficient, true, true, false);
    }

    private double potionMultiplier(LivingEntity attacker) {
        if (attacker == null) return 1;
        double percent = effectLevel(attacker, PotionEffectType.STRENGTH) * settings.strengthPotionPercent
                - effectLevel(attacker, PotionEffectType.WEAKNESS) * settings.weaknessPotionPercent;
        return Math.max(0, 1 + percent / 100);
    }

    private static int effectLevel(LivingEntity entity, PotionEffectType type) {
        PotionEffect effect = entity.getPotionEffect(type);
        return effect == null ? 0 : effect.getAmplifier() + 1;
    }

    private void fight(EntityDamageEvent event, LivingEntity victim, Attack attack, StatService.PendingDamage pending) {
        LivingEntity attacker = attack.attacker();
        StatSnapshot stats = attack.stats();
        double defense = attack.ignoreDefense() ? 0
                : DamageFormula.pierce(service.getStats(victim).get(DetailStat.DEFENSE), stats.get(DetailStat.ARMOR_PENETRATION));
        boolean critical = attack.canCrit() && ThreadLocalRandom.current().nextDouble(100) < stats.get(DetailStat.CRIT_CHANCE);

        double multiplier = service.damageMultiplier(victim, BuffDefinition::damageTaken);
        if (attacker != null) multiplier *= service.damageMultiplier(attacker, BuffDefinition::damageDealt);
        multiplier *= Math.max(0, 1 - effectLevel(victim, PotionEffectType.RESISTANCE) * 0.2);
        multiplier *= 1 - blockedRatio(event);
        // 정해진 만큼 주는 피해(반사 등)는 이미 PvP 배율이 들어간 값일 수 있어 다시 곱하지 않는다
        if (!attack.ignoreDefense() && attacker instanceof Player && victim instanceof Player && !attacker.equals(victim)) multiplier *= settings.pvp;

        double raw = attack.attack();
        double penetrated = defense;
        if (attacker != null) {
            RpgDamageEvent damageEvent = new RpgDamageEvent(attacker, victim, raw, penetrated, critical, multiplier, attack.triggerEffects());
            Bukkit.getPluginManager().callEvent(damageEvent);
            if (damageEvent.isCancelled()) {
                event.setCancelled(true);
                return;
            }
            raw = damageEvent.getAttack();
            penetrated = damageEvent.getDefense();
            critical = damageEvent.isCritical();
            multiplier = damageEvent.getMultiplier();
        }

        double damage = attack.ignoreDefense() ? raw : settings.formula.mitigate(raw, penetrated, stats.level());
        if (critical) damage *= stats.get(DetailStat.CRIT_DAMAGE) / 100;
        damage *= multiplier;
        damage = multiplier <= 0 ? 0 : Math.max(settings.minimumDamage, damage);

        // 바닐라처럼, 무적 시간에는 앞의 피해보다 큰 만큼만 들어간다
        if (pending == null && INVULNERABILITY != null && modifier(event, INVULNERABILITY) < 0) {
            double extra = damage - service.lastDamage(victim);
            if (extra <= 0) {
                event.setCancelled(true);
                return;
            }
            service.setLastDamage(victim, damage);
            damage = extra;
        } else if (pending == null) {
            service.setLastDamage(victim, damage);
        }
        write(event, victim, damage, attacker, critical, attack.triggerEffects(), pending);
    }

    /**
     * 낙하, 용암, 익사 등. 유저는 최대 체력에 비례해 늘려 레벨이 올라도 위험도가 같게 하고,
     * RPG 몬스터는 정해진 배율만 곱해 환경 피해로 쉽게 잡히지 않게 한다.
     */
    private void scaleEnvironment(EntityDamageEvent event, LivingEntity victim) {
        double factor;
        if (victim instanceof Player) factor = service.maxHealth(victim) / 20;
        else factor = service.hasOwnStats(victim) ? settings.vanillaMobAttack : 1;
        double damage = event.getFinalDamage() - modifier(event, DamageModifier.ABSORPTION);
        damage *= factor * service.damageMultiplier(victim, BuffDefinition::damageTaken);
        // 바닐라에서 체력을 조금 남기는 피해는 늘린 뒤에도 죽이지 않는다
        boolean survives = event.getCause() == DamageCause.POISON
                || event.getCause() == DamageCause.STARVATION && victim.getWorld().getDifficulty() != Difficulty.HARD;
        if (survives) damage = Math.min(damage, victim.getHealth() - 1);
        write(event, victim, Math.max(0, damage), null, false, false, null);
    }

    private void write(EntityDamageEvent event, LivingEntity victim, double damage, LivingEntity attacker, boolean critical,
                       boolean triggerEffects, StatService.PendingDamage pending) {
        double shielded = Math.min(damage, service.shield(victim));
        damage -= shielded;
        for (DamageModifier modifier : DamageModifier.values()) {
            if (!event.isApplicable(modifier)) continue;
            event.setDamage(modifier, switch (modifier) {
                case BASE -> damage;
                case ABSORPTION -> -Math.min(damage, victim.getAbsorptionAmount());
                default -> 0;
            });
        }
        results.put(event, new Result(attacker, damage, shielded, critical, triggerEffects, pending));
    }

    private static double modifier(EntityDamageEvent event, DamageModifier modifier) {
        return event.isApplicable(modifier) ? event.getDamage(modifier) : 0;
    }

    private static double blockedRatio(EntityDamageEvent event) {
        return event.getDamage() <= 0 ? 0 : Math.clamp(-modifier(event, DamageModifier.BLOCKING) / event.getDamage(), 0, 1);
    }

    // ==========================================
    // 피해가 확정된 뒤
    // ==========================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageApplied(EntityDamageEvent event) {
        Result result = results.remove(event);
        if (result == null || !(event.getEntity() instanceof LivingEntity victim)) return;
        if (result.shielded() > 0) service.consumeShield(victim, result.shielded());
        if (result.pending() != null) result.pending().markApplied();

        LivingEntity attacker = result.attacker();
        if (attacker == null) return;
        if (result.triggerEffects() && result.damage() > 0) {
            double dealt = Math.min(result.damage(), victim.getHealth() + victim.getAbsorptionAmount());
            service.heal(attacker, dealt * service.getStats(attacker).get(DetailStat.LIFESTEAL) / 100);
            double reflected = result.damage() * service.reflectPercent(victim) / 100;
            // 이 피해가 끝나기 전에 또 피해를 주면 순서가 꼬이므로 다음 틱에 돌려준다
            if (reflected > 0 && !attacker.equals(victim)) {
                Bukkit.getScheduler().runTask(plugin, () -> service.dealDamage(victim, attacker, DamageRequest.fixed(reflected)));
            }
        }
        Bukkit.getPluginManager().callEvent(new RpgDamageAppliedEvent(attacker, victim, result.damage(), result.critical(), result.triggerEffects()));
    }
}
