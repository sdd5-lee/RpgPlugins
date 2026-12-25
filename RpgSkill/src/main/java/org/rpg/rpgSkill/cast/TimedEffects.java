package org.rpg.rpgSkill.cast;

import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** RpgStat의 효과로 만들 수 없는 짧은 상태. 저장하지 않으며 죽거나 나가면 사라진다. */
public final class TimedEffects {

    /** 피해를 대신 받는 사람과 비율(%). */
    public record Guard(UUID guardian, double percent, long until) {
    }

    private record HealBoost(double percent, long until, boolean once) {
    }

    private record Taunt(UUID caster, long until) {
    }

    /** 잠깐 붙은 스탯. */
    private record TemporaryStat(UUID entity, String source, long until, boolean breakOnAttack) {
    }

    private static final class Evade {
        private int charges;
        private final long until;

        private Evade(int charges, long until) {
            this.charges = charges;
            this.until = until;
        }
    }

    private final RpgStatApi stats;
    private long clock;

    private final Map<UUID, Long> invulnerable = new HashMap<>();
    private final Map<UUID, Evade> evades = new HashMap<>();
    private final Map<UUID, Guard> guards = new HashMap<>();
    private final Map<UUID, Long> noFall = new HashMap<>();
    private final Map<UUID, List<HealBoost>> healBoosts = new HashMap<>();
    /** 공격하면 풀리는 RpgStat 효과. */
    private final Map<UUID, Map<String, Long>> fragileBuffs = new HashMap<>();
    private final List<TemporaryStat> temporaryStats = new ArrayList<>();
    private final Map<UUID, Taunt> taunts = new HashMap<>();
    /** 이 몬스터는 정한 시각까지 이 유저를 노리지 않는다. */
    private final Map<UUID, Taunt> ignored = new HashMap<>();

    public TimedEffects(RpgStatApi stats) {
        this.stats = stats;
    }

    /** 매 틱 부른다. */
    public void tick() {
        clock++;
        for (Iterator<TemporaryStat> it = temporaryStats.iterator(); it.hasNext(); ) {
            TemporaryStat stat = it.next();
            if (stat.until > clock) continue;
            it.remove();
            remove(stat);
        }
        if (clock % 100 != 0) return;
        invulnerable.values().removeIf(until -> until <= clock);
        evades.values().removeIf(evade -> evade.until <= clock);
        guards.values().removeIf(guard -> guard.until <= clock);
        noFall.values().removeIf(until -> until <= clock);
        taunts.values().removeIf(taunt -> taunt.until <= clock);
        ignored.values().removeIf(taunt -> taunt.until <= clock);
        healBoosts.values().removeIf(boosts -> {
            boosts.removeIf(boost -> boost.until <= clock);
            return boosts.isEmpty();
        });
        fragileBuffs.values().removeIf(buffs -> {
            buffs.values().removeIf(until -> until <= clock);
            return buffs.isEmpty();
        });
    }

    /** 죽거나 나간 유저의 상태를 지운다. */
    public void clear(Player player) {
        UUID uuid = player.getUniqueId();
        invulnerable.remove(uuid);
        evades.remove(uuid);
        guards.remove(uuid);
        noFall.remove(uuid);
        healBoosts.remove(uuid);
        fragileBuffs.remove(uuid);
        temporaryStats.removeIf(stat -> {
            if (!stat.entity.equals(uuid)) return false;
            stats.removeSource(player, stat.source);
            return true;
        });
    }

    public void clearAll() {
        temporaryStats.forEach(this::remove);
        temporaryStats.clear();
    }

    // ---- 피해 막기 ----

    public void dodge(Player player, int ticks) {
        invulnerable.merge(player.getUniqueId(), clock + ticks, Math::max);
    }

    public boolean isDodging(Player player) {
        return invulnerable.getOrDefault(player.getUniqueId(), 0L) > clock;
    }

    public void evade(Player player, int charges, int ticks) {
        evades.put(player.getUniqueId(), new Evade(charges, clock + ticks));
    }

    /** 공격 한 번을 피한다. 남은 횟수가 없으면 false. */
    public boolean useEvade(Player player) {
        Evade evade = evades.get(player.getUniqueId());
        if (evade == null || evade.until <= clock || evade.charges <= 0) return false;
        if (--evade.charges == 0) evades.remove(player.getUniqueId());
        return true;
    }

    public void preventFall(Player player, int ticks) {
        noFall.put(player.getUniqueId(), clock + ticks);
    }

    /** 이번 낙하 피해를 막는다. 한 번 쓰면 사라진다. */
    public boolean useNoFall(Player player) {
        Long until = noFall.remove(player.getUniqueId());
        return until != null && until > clock;
    }

    public void guard(Player protectedPlayer, Player guardian, double percent, int ticks) {
        guards.put(protectedPlayer.getUniqueId(), new Guard(guardian.getUniqueId(), percent, clock + ticks));
    }

    /** 대신 받아 주는 사람이 없으면 null. */
    public Guard guard(Player player) {
        Guard guard = guards.get(player.getUniqueId());
        return guard != null && guard.until > clock ? guard : null;
    }

    // ---- 회복 강화 ----

    /** @param once true면 다음 회복 한 번에만 적용한다 */
    public void boostHealing(Player player, double percent, int ticks, boolean once) {
        List<HealBoost> boosts = healBoosts.computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>());
        boosts.removeIf(boost -> boost.once == once); // 같은 종류는 쌓이지 않는다
        boosts.add(new HealBoost(percent, clock + ticks, once));
    }

    /** 지금 걸린 회복 강화의 합(%). 한 번짜리는 {@link #useHealBoost}를 부를 때 사라진다. */
    public double healBoost(Player player) {
        double total = 0;
        for (HealBoost boost : healBoosts.getOrDefault(player.getUniqueId(), List.of())) {
            if (boost.until > clock) total += boost.percent;
        }
        return total;
    }

    public void useHealBoost(Player player) {
        List<HealBoost> boosts = healBoosts.get(player.getUniqueId());
        if (boosts != null) boosts.removeIf(HealBoost::once);
    }

    // ---- 잠깐 붙는 스탯과 공격하면 풀리는 효과 ----

    public void addStat(LivingEntity entity, String source, StatModifier modifier, int ticks, boolean breakOnAttack) {
        temporaryStats.removeIf(stat -> stat.entity.equals(entity.getUniqueId()) && stat.source.equals(source));
        temporaryStats.add(new TemporaryStat(entity.getUniqueId(), source, clock + ticks, breakOnAttack));
        stats.setSource(entity, source, List.of(modifier));
    }

    public void breakOnAttack(LivingEntity entity, String buff, int ticks) {
        fragileBuffs.computeIfAbsent(entity.getUniqueId(), key -> new HashMap<>()).put(buff, clock + ticks);
    }

    /** 공격한 유저에게서 공격하면 풀리는 것을 없앤다. */
    public void onAttack(Player player) {
        Map<String, Long> buffs = fragileBuffs.remove(player.getUniqueId());
        if (buffs != null) {
            buffs.forEach((buff, until) -> {
                if (until > clock) stats.removeBuff(player, buff);
            });
        }
        temporaryStats.removeIf(stat -> {
            if (!stat.breakOnAttack || !stat.entity.equals(player.getUniqueId())) return false;
            remove(stat);
            return true;
        });
    }

    private void remove(TemporaryStat stat) {
        if (Bukkit.getEntity(stat.entity) instanceof LivingEntity entity) stats.removeSource(entity, stat.source);
    }

    // ---- 노리는 대상 ----

    public void taunt(Mob mob, Player caster, int ticks) {
        ignored.remove(mob.getUniqueId());
        taunts.put(mob.getUniqueId(), new Taunt(caster.getUniqueId(), clock + ticks));
        mob.setTarget(caster);
    }

    /** 도발한 유저. 없거나 노릴 수 없는 상태면 null. */
    public Player taunter(Mob mob) {
        Taunt taunt = taunts.get(mob.getUniqueId());
        if (taunt == null || taunt.until <= clock) return null;
        Player player = Bukkit.getPlayer(taunt.caster);
        return player != null && !player.isDead() && player.getWorld().equals(mob.getWorld()) ? player : null;
    }

    public void ignore(Mob mob, Player player, int ticks) {
        ignored.put(mob.getUniqueId(), new Taunt(player.getUniqueId(), clock + ticks));
        mob.setTarget(null);
    }

    public boolean isIgnoring(Mob mob, LivingEntity target) {
        Taunt taunt = ignored.get(mob.getUniqueId());
        return taunt != null && taunt.until > clock && taunt.caster.equals(target.getUniqueId());
    }

    /** 숨은 유저가 먼저 때리면 다시 노린다. */
    public void stopIgnoring(LivingEntity mob) {
        ignored.remove(mob.getUniqueId());
    }

    public void forget(LivingEntity entity) {
        taunts.remove(entity.getUniqueId());
        ignored.remove(entity.getUniqueId());
        temporaryStats.removeIf(stat -> stat.entity.equals(entity.getUniqueId()));
    }
}
