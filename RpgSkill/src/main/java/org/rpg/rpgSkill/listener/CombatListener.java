package org.rpg.rpgSkill.listener;

import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgSkill.cast.Passives;
import org.rpg.rpgSkill.cast.SkillActions;
import org.rpg.rpgSkill.cast.SkillCast;
import org.rpg.rpgSkill.cast.Targets;
import org.rpg.rpgSkill.cast.TimedEffects;
import org.rpg.rpgSkill.link.ItemLink;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.PassiveEffect;
import org.rpg.rpgSkill.skill.PassiveEffect.Kind;
import org.rpg.rpgSkill.skill.PassiveEffect.When;
import org.rpg.rpgSkill.skill.SkillDefinition;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgBuffApplyEvent;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;
import org.rpg.rpgStat.api.RpgDamageEvent;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** 전투에서 패시브와 짧은 상태를 적용한다. */
public final class CombatListener implements Listener, Passives {

    private record Hit(String skill, long time) {
    }

    private static final Set<String> SLOWS = Set.of("sluggish", "root");

    private final Plugin plugin;
    private final RpgStatApi stats;
    private final TimedEffects effects;
    private final Targets targets;
    private final ItemLink items;
    private SkillService service;
    private SkillActions actions;

    /** 유저가 적마다 마지막으로 맞힌 스킬. */
    private final Map<UUID, Map<UUID, Hit>> lastHits = new HashMap<>();
    /** 방패로 막은 시각. 다음 공격에 한 번 쓴다. */
    private final Map<UUID, Long> blocks = new HashMap<>();
    /** 패시브의 발동 간격. */
    private final Map<UUID, Map<String, Long>> triggerTimes = new HashMap<>();
    private boolean redirecting;

    public CombatListener(Plugin plugin, RpgStatApi stats, TimedEffects effects, Targets targets, ItemLink items) {
        this.plugin = plugin;
        this.stats = stats;
        this.effects = effects;
        this.targets = targets;
        this.items = items;
    }

    public void connect(SkillService service, SkillActions actions) {
        this.service = service;
        this.actions = actions;
    }

    public void forget(Player player) {
        lastHits.remove(player.getUniqueId());
        blocks.remove(player.getUniqueId());
        triggerTimes.remove(player.getUniqueId());
    }

    // ==========================================
    // 피해를 정하기 전
    // ==========================================

    /** RpgStat이 계산하기 전에 막아서 보호막이 닳지 않게 한다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onIncoming(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        DamageCause cause = event.getCause();
        if (cause == DamageCause.KILL || cause == DamageCause.SUICIDE || cause == DamageCause.VOID) return;
        boolean attack = event instanceof EntityDamageByEntityEvent && event.getDamage() > 0;
        if (cause == DamageCause.FALL && effects.useNoFall(player)) {
            event.setCancelled(true);
        } else if (effects.isDodging(player)) {
            event.setCancelled(true);
            if (attack) items.dodged(player);
        } else if (attack && effects.useEvade(player)) {
            event.setCancelled(true);
            player.sendMessage("§e[스킬] §f공격을 피했습니다.");
            items.dodged(player);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDamage(RpgDamageEvent event) {
        if (event.getAttacker() instanceof Player attacker && service.isLoaded(attacker)) {
            SkillActions.Strike strike = strikeOf(event.getAttacker(), event.getVictim());
            if (strike != null) {
                if (strike.forceCritical) event.setCritical(true);
                if (strike.pierce > 0) event.setDefense(event.getDefense() * pierceRatio(event, strike.pierce));
            }
            // 지속 피해와 반사에는 조건부 피해를 붙이지 않는다
            if (event.isTriggerEffects()) event.setMultiplier(event.getMultiplier() * (1 + damageBonus(attacker, event.getVictim(), strike) / 100));
        }
        if (event.getVictim() instanceof Player victim && !redirecting) protect(event, victim);
    }

    /** 이벤트의 방어력은 방어 관통을 이미 뺀 값이다. 관통이 extra%p 더 높았을 때의 값으로 바꾸는 비율을 구한다. */
    private double pierceRatio(RpgDamageEvent event, double extra) {
        // 방어 관통 스탯은 물리 피해에만 적용된다
        double own = event.getKind() == DamageKind.PHYSICAL ? stats.getStats(event.getAttacker()).get(DetailStat.ARMOR_PENETRATION) : 0;
        return own >= 100 ? 0 : Math.max(0, 100 - own - extra) / (100 - own);
    }

    private double damageBonus(Player attacker, LivingEntity victim, SkillActions.Strike strike) {
        double total = 0;
        for (SkillDefinition passive : service.usablePassives(attacker)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.kind() == Kind.DAMAGE && matches(effect, attacker, victim, strike)) total += value(attacker, passive, effect);
            }
        }
        return total;
    }

    private boolean matches(PassiveEffect effect, Player attacker, LivingEntity victim, SkillActions.Strike strike) {
        return switch (effect.when()) {
            case ALWAYS -> true;
            case TARGET_LOW -> Targets.healthRatio(victim) * 100 < effect.limit();
            case SELF_LOW -> Targets.healthRatio(attacker) * 100 < effect.limit();
            case FAR -> attacker.getWorld().equals(victim.getWorld()) && attacker.getLocation().distance(victim.getLocation()) > effect.limit();
            case SLOWED -> stats.getBuffs(victim).stream().map(BuffView::id).anyMatch(SLOWS::contains);
            case CHAINED -> {
                Hit last = lastHits.getOrDefault(attacker.getUniqueId(), Map.of()).get(victim.getUniqueId());
                yield strike != null && last != null && !last.skill.equals(strike.cast.skill().id())
                        && System.currentTimeMillis() - last.time <= effect.limit() * 1000;
            }
            case AFTER_BLOCK -> {
                Long blocked = blocks.get(attacker.getUniqueId());
                yield blocked != null && System.currentTimeMillis() - blocked <= effect.limit() * 1000;
            }
            default -> false;
        };
    }

    /** 동료가 주변에서 지켜 주는 효과. */
    private void protect(RpgDamageEvent event, Player victim) {
        double reduction = 0;
        for (Player ally : victim.getWorld().getPlayers()) {
            if (ally.equals(victim) || ally.isDead() || !targets.isAlly(ally, victim)) continue;
            double distance = ally.getLocation().distance(victim.getLocation());
            for (SkillDefinition passive : service.usablePassives(ally)) {
                for (PassiveEffect effect : passive.effects()) {
                    if (effect.kind() == Kind.ALLY_GUARD && distance <= effect.limit()) reduction = Math.max(reduction, value(ally, passive, effect));
                }
            }
        }
        if (guardian(victim) != null) reduction = 100 - (100 - reduction) * (1 - effects.guard(victim).percent() / 100);
        if (reduction > 0) event.setMultiplier(event.getMultiplier() * (1 - Math.min(reduction, 100) / 100));
    }

    /** 이 유저의 피해를 나눠 받는 유저. 없으면 null. */
    private Player guardian(Player victim) {
        TimedEffects.Guard guard = effects.guard(victim);
        if (guard == null) return null;
        Player guardian = Bukkit.getPlayer(guard.guardian());
        return guardian != null && !guardian.isDead() && guardian.getWorld().equals(victim.getWorld()) ? guardian : null;
    }

    /** RpgStat이 최종 피해를 적은 뒤에 확인한다. 같은 우선순위에서는 먼저 켜진 RpgStat이 먼저 불린다. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFatal(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !service.isLoaded(player)) return;
        DamageCause cause = event.getCause();
        if (cause == DamageCause.KILL || cause == DamageCause.SUICIDE || cause == DamageCause.VOID) return;
        if (event.getFinalDamage() < player.getHealth()) return;
        for (SkillDefinition passive : service.usablePassives(player)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.kind() != Kind.SURVIVE || !ready(player, passive, effect)) continue;
                event.setCancelled(true);
                player.setHealth(1);
                player.sendMessage("§e[스킬] §f쓰러지지 않고 버텼습니다: §a" + passive.name());
                fire(player, When.SURVIVED, null);
                return;
            }
        }
    }

    // ==========================================
    // 피해를 준 뒤
    // ==========================================

    @EventHandler
    public void onApplied(RpgDamageAppliedEvent event) {
        LivingEntity victim = event.getVictim();
        if (event.getAttacker() instanceof Player attacker && service.isLoaded(attacker)) {
            SkillActions.Strike strike = strikeOf(attacker, victim);
            if (strike != null) {
                strike.addDealt(event.getDamage());
                lastHits.computeIfAbsent(attacker.getUniqueId(), key -> new HashMap<>())
                        .put(victim.getUniqueId(), new Hit(strike.cast.skill().id(), System.currentTimeMillis()));
            }
            if (event.isTriggerEffects()) {
                blocks.remove(attacker.getUniqueId());
                effects.onAttack(attacker);
                effects.stopIgnoring(victim);
                fire(attacker, strike != null ? When.SKILL_HIT : When.BASIC_HIT, victim);
                if (event.isCritical()) {
                    fire(attacker, When.CRIT, victim);
                    refundOnCrit(attacker, strike);
                }
            }
        }
        if (victim instanceof Player player && !redirecting) {
            redirect(event, player);
            if (service.isLoaded(player) && event.isTriggerEffects()) fire(player, When.HURT, event.getAttacker());
        }
    }

    private SkillActions.Strike strikeOf(LivingEntity attacker, LivingEntity victim) {
        SkillActions.Strike strike = actions.strike();
        return strike != null && strike.victim.equals(victim) && strike.cast.caster().equals(attacker) ? strike : null;
    }

    /** 줄여 준 만큼을 지켜 주는 유저가 받는다. */
    private void redirect(RpgDamageAppliedEvent event, Player victim) {
        Player guardian = guardian(victim);
        if (guardian == null) return;
        double percent = effects.guard(victim).percent() / 100;
        if (percent >= 1) return;
        double share = event.getDamage() / (1 - percent) * percent;
        redirecting = true;
        try {
            stats.dealDamage(event.getAttacker(), guardian, DamageRequest.fixed(share));
        } finally {
            redirecting = false;
        }
    }

    private void refundOnCrit(Player player, SkillActions.Strike strike) {
        for (SkillDefinition passive : service.usablePassives(player)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.kind() != Kind.CRIT_REFUND) continue;
                service.reduceOthers(player, strike == null ? null : strike.cast.skill().id(), value(player, passive, effect));
            }
        }
    }

    @Override
    public void onMultiHit(SkillCast cast, int victims) {
        Player player = cast.caster();
        for (SkillDefinition passive : service.usablePassives(player)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.kind() != Kind.MULTI_REFUND || victims < effect.limit()) continue;
                double cooldown = service.cooldownOf(player, cast.skill(), cast.level());
                service.reduceCooldown(player, cast.skill().id(), cooldown * value(player, passive, effect) / 100);
            }
        }
    }

    /** 방패로 완전히 막았는지, 맞아서 체력이 기준 아래로 내려갔는지 본다. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !service.isLoaded(player)) return;
        if (event instanceof EntityDamageByEntityEvent && player.isBlocking() && event.getFinalDamage() <= 0) {
            blocks.put(player.getUniqueId(), System.currentTimeMillis());
        }
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        double before = player.getHealth() / max.getValue() * 100;
        double after = (player.getHealth() - event.getFinalDamage()) / max.getValue() * 100;
        if (after <= 0) return;
        for (SkillDefinition passive : service.usablePassives(player)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.when() == When.LOW_HEALTH && before >= effect.limit() && after < effect.limit()) launch(player, passive, effect, null);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        effects.forget(dead);
        lastHits.values().forEach(hits -> hits.remove(dead.getUniqueId()));
        Player killer = dead.getKiller();
        if (killer != null && service.isLoaded(killer) && Targets.isEnemyKind(dead)) fire(killer, When.KILL, dead);
    }

    private void fire(Player player, When when, LivingEntity other) {
        for (SkillDefinition passive : service.usablePassives(player)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.when() == when) launch(player, passive, effect, other);
            }
        }
    }

    private void launch(Player player, SkillDefinition passive, PassiveEffect effect, LivingEntity other) {
        if (effect.chance() != null) {
            double chance = passive.value(effect.chance(), service.getSkillLevel(player, passive.id()));
            if (ThreadLocalRandom.current().nextDouble(100) >= chance) return;
        }
        if (!ready(player, passive, effect)) return;
        // 피해 이벤트가 끝난 뒤에 시전해서 계산 중인 피해와 섞이지 않게 한다
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (service.hasSkill(player, passive.id()) && !player.isDead()) service.trigger(player, passive, other);
        });
    }

    /** 발동 간격이 지났으면 새로 시작하고 true. */
    private boolean ready(Player player, SkillDefinition passive, PassiveEffect effect) {
        if (effect.cooldown() == null) return true;
        double seconds = passive.value(effect.cooldown(), service.getSkillLevel(player, passive.id()));
        // 버티기처럼 간격이 긴 것은 재접속해도 이어지도록 저장한다
        if (effect.kind() == Kind.SURVIVE) {
            if (service.getCooldown(player, passive.id()) > 0) return false;
            service.startCooldown(player, passive.id(), seconds);
            return true;
        }
        Map<String, Long> times = triggerTimes.computeIfAbsent(player.getUniqueId(), key -> new HashMap<>());
        String key = passive.id() + ":" + effect.when();
        long now = System.currentTimeMillis();
        if (times.getOrDefault(key, 0L) > now) return false;
        times.put(key, now + Math.round(seconds * 1000));
        return true;
    }

    // ==========================================
    // 회복과 효과
    // ==========================================

    @Override
    public double healBonus(Player healer, LivingEntity target) {
        double total = 0;
        for (SkillDefinition passive : service.usablePassives(healer)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.kind() != Kind.HEAL) continue;
                if (effect.limit() > 0 && Targets.healthRatio(target) * 100 >= effect.limit()) continue;
                total += value(healer, passive, effect);
            }
        }
        return total;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBuff(RpgBuffApplyEvent event) {
        if (!(event.getSource() instanceof Player source) || !service.isLoaded(source)) return;
        double bonus = 0;
        for (SkillDefinition passive : service.usablePassives(source)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.kind() == Kind.BUFF_TIME && effect.buff().equals(event.getBuffId())) bonus += value(source, passive, effect);
            }
        }
        if (bonus > 0) event.setTicks((int) Math.round(event.getTicks() * (1 + bonus / 100)));
    }

    // ==========================================
    // 노리는 대상
    // ==========================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        Player taunter = effects.taunter(mob);
        if (taunter != null) {
            if (!taunter.equals(event.getTarget())) event.setTarget(taunter);
        } else if (event.getTarget() instanceof LivingEntity target && effects.isIgnoring(mob, target)) {
            event.setCancelled(true);
        }
    }

    private double value(Player player, SkillDefinition passive, PassiveEffect effect) {
        return passive.value(effect.value(), service.getSkillLevel(player, passive.id()));
    }
}
