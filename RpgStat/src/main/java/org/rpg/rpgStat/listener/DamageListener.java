package org.rpg.rpgStat.listener;

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.util.Vector;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;
import org.rpg.rpgStat.api.RpgDamageEvent;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.StatSnapshot;
import org.rpg.rpgStat.buff.BuffDefinition;
import org.rpg.rpgStat.core.DamageFormula;
import org.rpg.rpgStat.core.StatService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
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

    /** 이만큼 찬 공격에만 휩쓸기가 나간다. 바닐라와 같다. */
    private static final float SWEEP_CHARGE = 0.9f;

    /**
     * 공격자의 스탯과 공격 계수.
     *
     * @param sweeps 막대기로 만든 검처럼 플러그인이 휩쓸기를 대신해야 하는 공격인지
     */
    private record Attack(LivingEntity attacker, Projectile projectile, StatSnapshot stats, DamageKind kind, double attack, boolean canCrit,
                          boolean triggerEffects, boolean ignoreDefense, boolean sweeps) {
    }

    private record Result(LivingEntity attacker, Projectile projectile, DamageKind kind, double attack, double damage, double shielded,
                          boolean critical, boolean triggerEffects, StatService.PendingDamage pending, boolean sweeps) {
    }

    /** 공격을 시작한 순간의 충전율. */
    private record Swing(UUID attacker, float charge) {
    }

    /** Paper에만 있는 이벤트라 이름으로 찾는다. */
    private static final String ATTACK_START_EVENT = "io.papermc.paper.event.player.PrePlayerAttackEntityEvent";

    /** Paper에만 있는 값이라 이름으로 찾는다. Spigot에서는 null. */
    private static final DamageModifier INVULNERABILITY = Arrays.stream(DamageModifier.values())
            .filter(modifier -> modifier.name().equals("INVULNERABILITY_REDUCTION")).findFirst().orElse(null);

    private final JavaPlugin plugin;
    private final StatService service;
    private final VanillaEquipment equipment;
    /** HIGHEST와 MONITOR 사이에만 쓴다. 그사이 취소되면 이벤트와 함께 사라진다. */
    private final Map<EntityDamageEvent, Result> results = new WeakHashMap<>();
    /** 공격 하나가 시작돼 피해 이벤트가 나올 때까지만 쓴다. */
    private Swing swing;

    public DamageListener(JavaPlugin plugin, StatService service, VanillaEquipment equipment) {
        this.plugin = plugin;
        this.service = service;
        this.equipment = equipment;
    }

    /**
     * 서버는 피해 이벤트를 부르기 전에 공격 충전율을 0으로 되돌린다.
     * 그 안에서 읽으면 평타가 언제나 최소 피해가 되므로, 공격을 시작할 때 읽어 둔다.
     */
    public void trackSwings() {
        try {
            Class<? extends Event> type = Class.forName(ATTACK_START_EVENT).asSubclass(Event.class);
            Bukkit.getPluginManager().registerEvent(type, this, EventPriority.MONITOR, (listener, event) -> {
                Player attacker = ((PlayerEvent) event).getPlayer();
                swing = new Swing(attacker.getUniqueId(), attacker.getAttackCooldown());
            }, plugin, true);
        } catch (ClassNotFoundException e) {
            plugin.getLogger().warning("이 서버에는 공격 시작 이벤트가 없습니다. 기본 공격이 최소 피해만 줄 수 있으니 Paper를 써 주세요.");
        }
    }

    private float takeCharge(Player attacker) {
        Swing last = swing;
        swing = null;
        return last != null && last.attacker().equals(attacker.getUniqueId()) ? last.charge() : attacker.getAttackCooldown();
    }

    // ==========================================
    // 행동 제한
    // ==========================================

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        // 화살, 물약, TNT처럼 직접 때리지 않은 피해도 일으킨 유저로 판단한다
        if (event.getEntity() instanceof Player victim && event.getDamageSource().getCausingEntity() instanceof Player attacker
                && service.isPvpBlocked(attacker, victim)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPotionSplash(PotionSplashEvent event) {
        if (!(event.getPotion().getShooter() instanceof Player thrower) || !isHarmful(event.getPotion().getEffects())) return;
        for (LivingEntity victim : event.getAffectedEntities()) {
            if (service.isPvpBlocked(thrower, victim)) event.setIntensity(victim, 0);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPotionCloud(AreaEffectCloudApplyEvent event) {
        AreaEffectCloud cloud = event.getEntity();
        if (!(cloud.getSource() instanceof Player thrower)) return;
        List<PotionEffect> effects = new ArrayList<>(cloud.getCustomEffects());
        if (cloud.getBasePotionType() != null) effects.addAll(cloud.getBasePotionType().getPotionEffects());
        if (isHarmful(effects)) event.getAffectedEntities().removeIf(victim -> service.isPvpBlocked(thrower, victim));
    }

    private static boolean isHarmful(Collection<PotionEffect> effects) {
        return effects.stream().anyMatch(effect -> effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL);
    }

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
            if (service.shot(event.getEntity()) == null) service.trackShot(event.getEntity(), service.getStats(player), 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !service.hasOwnStats(player)) return;
        equipment.refresh(player);
        StatSnapshot stats = service.statsWith(player, equipment.bowModifiers(event.getBow()));
        service.trackShot(event.getProjectile(), stats, Math.clamp(event.getForce(), 0, 1));
    }

    @EventHandler
    public void onRemove(EntityRemoveEvent event) {
        service.forgetShot(event.getEntity());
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
            if (!service.isManaged(victim)) return;
            if (service.isEnvironmentHitTooSoon(victim, event.getCause())) event.setCancelled(true);
            else scaleEnvironment(event, victim);
            return;
        }
        boolean attackerManaged = attack.attacker() == null || service.isManaged(attack.attacker());
        if (!attackerManaged && !service.isManaged(victim)) return; // 바닐라 몬스터끼리는 바닐라 그대로
        if (pending == null && isSpearCharge(event, attack) && service.isChargeHitTooSoon((Player) attack.attacker(), victim)) {
            event.setCancelled(true);
            return;
        }
        fight(event, victim, attack, pending);
    }

    /** 창을 든 채 우클릭을 누르고 달려가 부딪히는 공격. 찌르기는 손을 들지 않는다. */
    private static boolean isSpearCharge(EntityDamageEvent event, Attack attack) {
        return event.getDamageSource().getDamageType() == DamageType.SPEAR
                && attack.attacker() instanceof Player player && player.isHandRaised();
    }

    private Attack fromRequest(StatService.PendingDamage pending) {
        DamageRequest request = pending.request;
        // 건 대상이 접속을 끊은 지속 피해는 맞는 대상의 레벨로 계산한다
        StatSnapshot stats = service.getStats(pending.attacker != null ? pending.attacker : pending.victim);
        DamageKind kind = request.kindFor(stats);
        return new Attack(pending.attacker, null, stats, kind, service.requestedAttack(pending.attacker, stats, kind, request),
                request.canCrit(), request.triggerEffects(), request.ignoreDefense(), false);
    }

    /** 스탯으로 계산할 공격이 아니면 null. */
    private Attack fromEvent(EntityDamageEvent event) {
        if (!(event instanceof EntityDamageByEntityEvent byEntity)) return null;

        LivingEntity attacker;
        Projectile shotBy = null;
        double coefficient = 1;
        boolean sweeps = false;
        StatSnapshot stats = null;
        DamageKind kind = DamageKind.PHYSICAL;
        if (byEntity.getDamager() instanceof Projectile projectile) {
            if (event.getCause() != DamageCause.PROJECTILE || !(projectile.getShooter() instanceof LivingEntity shooter)) return null;
            attacker = shooter;
            shotBy = projectile;
            StatService.Shot shot = service.shot(projectile);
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
                        // 메이스 낙하와 창 돌진의 추가 피해는 바닐라 피해에만 들어 있어, 스탯으로 계산하면 저절로 빠진다
                        kind = equipment.attackKind(own.getInventory().getItemInMainHand());
                        // 제곱으로 줄여서, 빠르게 연타해도 제대로 휘두르는 것보다 강해지지 않는다
                        // 돌진은 휘두르는 공격이 아니므로 충전율 대신 맞는 간격으로 제한한다
                        boolean charge = event.getDamageSource().getDamageType() == DamageType.SPEAR && own.isHandRaised();
                        float swung = takeCharge(own);
                        coefficient = charge ? 1 : swung * swung;
                        sweeps = swung > SWEEP_CHARGE && own.isOnGround() && !own.isSprinting() && isSweeper(own.getInventory().getItemInMainHand());
                    }
                }
                case ENTITY_SWEEP_ATTACK -> coefficient = service.settings().sweep;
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
        if (!(attacker instanceof Player)) kind = service.attackKind(attacker);
        double base = service.hasOwnStats(attacker)
                ? service.baseAttack(attacker, stats, kind)
                // 스탯이 없는 바닐라 몬스터는 자기 피해를 공격력으로 바꾼다. 힘 포션은 이미 들어 있다
                : service.attackFrom(attacker, event.getDamage() * service.settings().vanillaMobAttack);
        return new Attack(attacker, shotBy, stats, kind, base * coefficient, true, true, false, sweeps);
    }

    private static boolean isSweeper(ItemStack weapon) {
        return weapon.hasItemMeta() && weapon.getItemMeta().getPersistentDataContainer().has(RpgStatApi.SWEEP_KEY, PersistentDataType.BOOLEAN);
    }

    /** 맞은 대상 바로 옆의 적도 벤다. 바닐라의 휩쓸기와 같은 범위다. */
    private void sweep(Player attacker, LivingEntity victim, DamageKind kind) {
        if (service.settings().sweep <= 0 || !attacker.isOnline() || attacker.isDead() || !attacker.getWorld().equals(victim.getWorld())) return;
        double yaw = Math.toRadians(attacker.getLocation().getYaw());
        Vector forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        for (Entity near : victim.getWorld().getNearbyEntities(victim.getBoundingBox().expand(1, 0.25, 1))) {
            if (!(near instanceof LivingEntity other) || near instanceof ArmorStand || other.equals(attacker) || other.equals(victim)
                    || other.isDead() || other.getLocation().distanceSquared(attacker.getLocation()) >= 9) continue;
            service.dealDamage(attacker, other, DamageRequest.basic(kind, service.settings().sweep));
        }
        attacker.getWorld().spawnParticle(Particle.SWEEP_ATTACK, attacker.getLocation().add(forward).add(0, attacker.getHeight() / 2, 0), 1, 0, 0, 0, 0);
        attacker.getWorld().playSound(attacker.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1, 1);
    }

    private void fight(EntityDamageEvent event, LivingEntity victim, Attack attack, StatService.PendingDamage pending) {
        LivingEntity attacker = attack.attacker();
        StatSnapshot stats = attack.stats();
        double defense = attack.ignoreDefense() ? 0 : service.getStats(victim).get(attack.kind().defense());
        // 방어 관통은 물리 피해에만 적용한다
        if (attack.kind() == DamageKind.PHYSICAL) defense = DamageFormula.pierce(defense, stats.get(DetailStat.ARMOR_PENETRATION));
        boolean critical = attack.canCrit() && ThreadLocalRandom.current().nextDouble(100) < stats.get(DetailStat.CRIT_CHANCE);

        double multiplier = service.damageMultiplier(victim, BuffDefinition::damageTaken);
        if (attacker != null) multiplier *= service.damageMultiplier(attacker, BuffDefinition::damageDealt);
        multiplier *= Math.max(0, 1 - StatService.effectLevel(victim, PotionEffectType.RESISTANCE) * 0.2);
        multiplier *= 1 - blockedRatio(event);
        // 정해진 만큼 주는 피해(반사 등)는 이미 PvP 배율이 들어간 값일 수 있어 다시 곱하지 않는다
        if (!attack.ignoreDefense() && attacker instanceof Player && victim instanceof Player && !attacker.equals(victim)) multiplier *= service.settings().pvp;

        double raw = attack.attack();
        double penetrated = defense;
        if (attacker != null) {
            RpgDamageEvent damageEvent = new RpgDamageEvent(attacker, victim, attack.projectile(), attack.kind(),
                    pending == null || pending.request.basic(), raw, penetrated,
                    critical, multiplier, attack.triggerEffects());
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

        double damage = attack.ignoreDefense() ? raw : service.settings().formula.mitigate(raw, penetrated, stats.level());
        if (critical) damage *= stats.get(DetailStat.CRIT_DAMAGE) / 100;
        damage *= multiplier;
        damage = multiplier <= 0 ? 0 : Math.max(service.settings().minimumDamage, damage);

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
        write(event, victim, damage, attack, raw, critical, pending);
    }

    /**
     * 낙하, 용암, 익사 등. 유저는 최대 체력에 비례해 늘려 레벨이 올라도 위험도가 같게 하되 낙하는 바닐라 숫자 그대로 두고,
     * RPG 몬스터는 정해진 배율만 곱해 환경 피해로 쉽게 잡히지 않게 한다.
     */
    private void scaleEnvironment(EntityDamageEvent event, LivingEntity victim) {
        double factor;
        if (victim instanceof Player) factor = event.getCause() == DamageCause.FALL ? 1 : service.maxHealth(victim) / 20;
        else factor = service.hasOwnStats(victim) ? service.settings().vanillaMobAttack : 1;
        double damage = event.getFinalDamage() - modifier(event, DamageModifier.ABSORPTION);
        damage *= factor * service.damageMultiplier(victim, BuffDefinition::damageTaken);
        // 바닐라에서 체력을 조금 남기는 피해는 늘린 뒤에도 죽이지 않는다
        boolean survives = event.getCause() == DamageCause.POISON
                || event.getCause() == DamageCause.STARVATION && victim.getWorld().getDifficulty() != Difficulty.HARD;
        if (survives) damage = Math.min(damage, victim.getHealth() - 1);
        write(event, victim, Math.max(0, damage), null, 0, false, null);
    }

    private void write(EntityDamageEvent event, LivingEntity victim, double damage, Attack attack, double raw,
                       boolean critical, StatService.PendingDamage pending) {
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
        results.put(event, new Result(attack == null ? null : attack.attacker(), attack == null ? null : attack.projectile(),
                attack == null ? null : attack.kind(), raw,
                damage, shielded, critical, attack != null && attack.triggerEffects(), pending,
                attack != null && attack.sweeps()));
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
        Bukkit.getPluginManager().callEvent(new RpgDamageAppliedEvent(attacker, victim, result.projectile(), result.kind(),
                result.pending() == null || result.pending().request.basic(), result.attack(),
                result.damage(), result.critical(), result.triggerEffects(), result.pending() == null && result.projectile() == null));
        // 이 피해가 끝난 뒤에 베도록 다음 틱에 한다
        if (result.sweeps() && attacker instanceof Player player) Bukkit.getScheduler().runTask(plugin, () -> sweep(player, victim, result.kind()));
    }
}
