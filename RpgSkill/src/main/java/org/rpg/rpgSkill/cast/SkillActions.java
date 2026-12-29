package org.rpg.rpgSkill.cast;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.rpg.rpgSkill.api.SkillReviveEvent;
import org.rpg.rpgSkill.motion.Motion;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** MythicMobs 스킬에서 쓰는 부품. 피해, 회복, 효과는 모두 RpgStat을 거친다. */
public final class SkillActions {

    @FunctionalInterface
    public interface Action {
        /**
         * @param inherited MythicMobs가 넘겨준 대상. 투사체에 맞은 적이 들어 있다
         * @param origin    MythicMobs가 넘겨준 자리
         */
        void run(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin);
    }

    /** 지금 주고 있는 스킬 피해. 피해 이벤트에서 스킬의 추가 효과를 적용할 때 쓴다. */
    public static final class Strike {
        public final SkillCast cast;
        public final LivingEntity victim;
        public final double pierce;
        public final boolean forceCritical;
        private double dealt;

        private Strike(SkillCast cast, LivingEntity victim, double pierce, boolean forceCritical) {
            this.cast = cast;
            this.victim = victim;
            this.pierce = pierce;
            this.forceCritical = forceCritical;
        }

        public void addDealt(double damage) {
            dealt += damage;
        }
    }

    /** 이 거리 안의 부채꼴은 칼로 벤 것처럼 그린다. */
    private static final double SLASH_RANGE = 6;
    /** 휘두른 무기의 궤적이 그리는 반지름. */
    private static final double SWING_RADIUS = 3;
    private static final int TRAP_CHECK_TICKS = 4;
    private static final double GRAVITY = 0.08;
    /** 노리는 대상에서 벗어난 뒤 다시 노리지 않는 시간. */
    private static final int IGNORE_TICKS = 100;
    private static final int LONGEST_BUFF_TICKS = 1200;

    private final Plugin plugin;
    private final RpgStatApi stats;
    private final Targets targets;
    private final TimedEffects effects;
    private final Passives passives;
    private final Motion motion;
    private final Map<String, Action> actions = new LinkedHashMap<>();
    private final Set<String> warned = new HashSet<>();
    private SkillEngine engine = SkillEngine.NONE;
    private Strike strike;

    public SkillActions(Plugin plugin, RpgStatApi stats, Targets targets, TimedEffects effects, Passives passives, Motion motion) {
        this.plugin = plugin;
        this.stats = stats;
        this.targets = targets;
        this.effects = effects;
        this.passives = passives;
        this.motion = motion;
        actions.put("rpghit", this::hit);
        actions.put("rpgtrap", this::trap);
        actions.put("rpgwall", this::wall);
        actions.put("rpgheal", this::heal);
        actions.put("rpgbuff", this::buff);
        actions.put("rpgcleanse", this::cleanse);
        actions.put("rpgtaunt", this::taunt);
        actions.put("rpgescape", this::escape);
        actions.put("rpgdash", this::dash);
        actions.put("rpgleap", this::leap);
        actions.put("rpgblink", this::blink);
        actions.put("rpghook", this::hook);
        actions.put("rpgdodge", this::dodge);
        actions.put("rpgstats", this::stats);
        actions.put("rpgguard", this::guard);
        actions.put("rpghealpower", this::healPower);
        actions.put("rpgrevive", this::revive);
        actions.put("rpgchannel", this::channel);
        actions.put("rpgeffect", this::effect);
    }

    public void setEngine(SkillEngine engine) {
        this.engine = engine;
    }

    /** 없으면 null. */
    public Action find(String name) {
        return actions.get(name.toLowerCase(Locale.ROOT));
    }

    /** 스킬 피해를 주는 중이 아니면 null. */
    public Strike strike() {
        return strike;
    }

    // ==========================================
    // 피해
    // ==========================================

    private void hit(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        int hits = Math.max(1, params.integer("hits", 1));
        int interval = Math.max(1, params.integer("interval", 4));
        int chain = params.integer("chain", 0);
        double ramp = params.number("ramp", 0);
        // 정한 자리에 쏟아지는 스킬은 시선을 돌려도 자리가 바뀌지 않는다
        Location fixed = params.text("at", "self").equals("self") ? null : center(cast, params, origin);
        // 인원이 정해진 스킬은 처음에 고른 적만 때린다. 한 명이 먼저 쓰러져도 나머지는 끝까지 맞는다
        boolean keep = chain > 0 || params.has("max") || params.text("shape", "aim").equals("aim");
        List<LivingEntity> chosen = keep ? select(cast, params, inherited, fixed) : null;

        for (int i = 0; i < hits; i++) {
            // 뒤로 갈수록 강해지는 스킬도 모두 맞히면 적어 둔 피해가 되게 나눈다
            double share = (1 + ramp * i) / (hits + ramp * hits * (hits - 1) / 2.0);
            boolean first = i == 0;
            int turn = i;
            if (chain > 0) {
                chain(cast, params, chosen, share, i * interval, chain);
                if (first) reportMultiHit(cast, chosen.size());
                continue;
            }
            later(cast, i * interval, () -> {
                List<LivingEntity> victims = keep ? chosen.stream().filter(victim -> canStrike(cast, victim)).toList()
                        : select(cast, params, inherited, fixed);
                show(cast, params, fixed, victims, turn);
                int struck = strikeAll(cast, params, victims, share, fixed);
                if (first) reportMultiHit(cast, struck);
            });
        }
    }

    /** 고른 적을 한 명씩 차례로 때린다. leap=true면 때릴 적에게 뛰어든다. */
    private void chain(SkillCast cast, Params params, List<LivingEntity> victims, double share, int delay, int gap) {
        for (int i = 0; i < victims.size(); i++) {
            LivingEntity victim = victims.get(i);
            LivingEntity previous = i == 0 ? null : victims.get(i - 1);
            later(cast, delay + i * gap, () -> {
                if (!canStrike(cast, victim)) return;
                Location from = previous != null && previous.getWorld().equals(victim.getWorld()) ? Targets.center(previous) : hand(cast.caster());
                strikeMark(cast, params, from, victim);
                playSound(params, victim.getLocation());
                if (params.flag("leap", false)) rush(cast.caster(), victim.getLocation());
                strikeAll(cast, params, List.of(victim), share, null);
            });
        }
    }

    private static boolean canStrike(SkillCast cast, LivingEntity victim) {
        return Targets.isEnemy(victim) && victim.getWorld().equals(cast.caster().getWorld());
    }

    /** 스킬 하나가 여러 명을 맞혔을 때의 패시브. 첫 타격에서 한 번만 센다. */
    private void reportMultiHit(SkillCast cast, int victims) {
        if (victims > 0 && !cast.passive() && !cast.free() && cast.claimMultiHit()) passives.onMultiHit(cast, victims);
    }

    private void trap(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Location spot = center(cast, params, origin);
        double radius = params.number("radius", 1.5);
        int life = params.ticks("life", 20);
        new BukkitRunnable() {
            private int age;

            @Override
            public void run() {
                age += TRAP_CHECK_TICKS;
                if (!cast.active() || age > life || !spot.getWorld().isChunkLoaded(spot.getBlockX() >> 4, spot.getBlockZ() >> 4)) {
                    cancel();
                    return;
                }
                List<LivingEntity> victims = limit(targets.circle(spot, radius), params.integer("max", 1));
                if (victims.isEmpty()) {
                    if (age % 20 == 0) showAt(params, spot, radius);
                    return;
                }
                cancel();
                playSound(params, spot);
                if (moves(cast, params)) motion.shockwave(spot, radius, Tint.of(cast, params));
                strikeAll(cast, params, victims, 1, spot);
            }
        }.runTaskTimer(plugin, TRAP_CHECK_TICKS, TRAP_CHECK_TICKS);
    }

    /** 앞을 가로막는 벽. 닿은 적은 한 번만 맞는다. */
    private void wall(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Player caster = cast.caster();
        double width = params.number("width", 5);
        int life = params.ticks("life", 4);
        Vector forward = facing(caster);
        Vector side = forward.clone().rotateAroundY(Math.PI / 2);
        Location from = caster.getLocation().add(forward.multiply(params.number("distance", 3)))
                .subtract(side.clone().multiply(width / 2)).add(0, 1, 0);
        playSound(params, caster.getLocation());
        Set<UUID> struck = new HashSet<>();
        new BukkitRunnable() {
            private int age;

            @Override
            public void run() {
                if (!cast.active() || age > life || !caster.getWorld().equals(from.getWorld())) {
                    cancel();
                    return;
                }
                if (age % 8 == 0) {
                    for (double height = -0.8; height <= 1.6; height += 0.8) {
                        Location start = from.clone().add(0, height, 0);
                        drawLine(params, start, start.clone().add(side.clone().multiply(width)));
                    }
                }
                List<LivingEntity> touched = targets.line(caster, from, side, width, 0.8).stream()
                        .filter(victim -> struck.add(victim.getUniqueId())).toList();
                strikeAll(cast, params, touched, 1, null);
                age += TRAP_CHECK_TICKS;
            }
        }.runTaskTimer(plugin, 0, TRAP_CHECK_TICKS);
    }

    private LivingEntity aimedTarget(SkillCast cast, Params params) {
        return cast.target() != null && !(cast.target() instanceof Player) ? cast.target()
                : targets.aimedEnemy(cast.caster(), params.number("range", 20));
    }

    private List<LivingEntity> select(SkillCast cast, Params params, List<LivingEntity> inherited, Location fixed) {
        Player caster = cast.caster();
        double range = params.number("range", 5);
        int max = params.integer("max", 0);
        String shape = params.text("shape", "aim");
        List<LivingEntity> found = switch (shape) {
            case "hit" -> inherited.stream().filter(Targets::isEnemy).toList();
            case "circle" -> targets.circle(fixed != null ? fixed : caster.getLocation(), params.number("radius", 4));
            case "cone" -> targets.cone(caster, range, params.number("angle", 90), false);
            case "line" -> {
                Location from = caster.getEyeLocation();
                yield targets.line(caster, from, from.getDirection(), range, params.number("radius", 1));
            }
            case "aim" -> {
                LivingEntity aimed = aimedTarget(cast, params);
                if (aimed == null || !canStrike(cast, aimed)) yield List.of();
                if (max <= 1) yield List.of(aimed);
                // 겨눈 적부터 시작해서 그 주변의 적으로 이어진다
                yield targets.circle(aimed.getLocation(), params.number("radius", 6));
            }
            default -> throw new IllegalArgumentException("없는 shape입니다: " + shape);
        };
        return limit(found, max);
    }

    private static List<LivingEntity> limit(List<LivingEntity> found, int max) {
        return max > 0 && found.size() > max ? found.subList(0, max) : found;
    }

    /** 맞힌 수를 돌려준다. */
    private int strikeAll(SkillCast cast, Params params, List<LivingEntity> victims, double share, Location center) {
        if (victims.isEmpty()) return 0;
        double coefficient = params.number("damage", 0) / 100 * share;
        String critical = params.text("crit", "");
        double dealt = 0;
        int struck = 0;
        for (LivingEntity victim : List.copyOf(victims)) {
            if (victim.isDead()) continue;
            if (coefficient > 0) {
                boolean force = critical.equals("always") || critical.equals("full") && Targets.healthRatio(victim) >= 0.999;
                Strike current = new Strike(cast, victim, params.number("pierce", 0), force);
                if (!deal(current, coefficient)) continue;
                dealt += current.dealt;
            }
            struck++;
            effects.stopIgnoring(victim);
            if (params.has("buff")) applyBuffs(cast, params, victim, params.text("buff", ""));
            if (params.has("taunt") && victim instanceof Mob mob) effects.taunt(mob, cast.caster(), params.ticks("taunt", 0));
            if (params.has("glow")) victim.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, params.ticks("glow", 0), 0, false, false));
            push(cast.caster(), victim, params, center);
        }
        if (params.has("drain")) healBy(cast, cast.caster(), dealt * params.number("drain", 0) / 100);
        if (params.has("share") && dealt > 0) {
            healBy(cast, targets.weakestAlly(cast.caster(), 20), dealt * params.number("share", 0) / 100);
        }
        if (params.has("allyheal") && struck > 0) {
            for (Player ally : targets.allies(cast.caster(), cast.caster().getLocation(), 12)) {
                healPercent(cast, ally, params.number("allyheal", 0) * struck);
            }
        }
        return struck;
    }

    private boolean deal(Strike current, double coefficient) {
        Strike previous = strike;
        strike = current;
        try {
            return stats.dealDamage(current.cast.caster(), current.victim, new DamageRequest(current.cast.skill().kind(), coefficient, -1,
                    true, !current.cast.passive(), false));
        } finally {
            strike = previous;
        }
    }

    private static void push(Player caster, LivingEntity victim, Params params, Location center) {
        double away = params.number("knockback", 0);
        double toward = params.number("pull", 0);
        if (away == 0 && toward == 0) return;
        AttributeInstance resistance = victim.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        double scale = resistance == null ? 1 : 1 - Math.clamp(resistance.getValue(), 0, 1);
        if (scale <= 0) return;
        Location from = center != null ? center : caster.getLocation();
        Vector direction = victim.getLocation().toVector().subtract(from.toVector()).setY(0);
        double gap = direction.length();
        if (gap < 0.1) direction = caster.getLocation().getDirection().setY(0);
        if (direction.lengthSquared() < 0.0001) return;
        direction.normalize();
        // 가운데를 지나쳐 날아가지 않게 남은 거리까지만 당긴다
        double distance = away > 0 ? away : -Math.min(toward, Math.max(0, gap - 1.2));
        victim.setVelocity(direction.multiply(speedFor(distance) * scale).setY(0.25 * scale));
    }

    // ==========================================
    // 회복과 효과
    // ==========================================

    private void heal(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        int hits = Math.max(1, params.integer("hits", 1));
        int interval = Math.max(1, params.integer("interval", 20));
        Location fixed = params.text("at", "self").equals("self") ? null : center(cast, params, origin);
        for (int i = 0; i < hits; i++) {
            later(cast, i * interval, () -> {
                double amount = params.number("amount", 0);
                List<LivingEntity> receivers = receivers(cast, params, inherited, fixed);
                for (LivingEntity receiver : receivers) {
                    healPercent(cast, receiver, amount);
                    bless(cast, params, receiver.getLocation(), 0.6);
                }
                effects.useHealBoost(cast.caster());
                playSound(params, cast.caster().getLocation());
            });
        }
    }

    /** 시전자의 최대 체력에 비례해 회복한다. */
    private void healPercent(SkillCast cast, LivingEntity target, double percent) {
        healBy(cast, target, stats.getStats(cast.caster()).get(DetailStat.MAX_HEALTH) * percent / 100);
    }

    private void healBy(SkillCast cast, LivingEntity target, double amount) {
        if (amount <= 0 || target.isDead()) return;
        double bonus = effects.healBoost(cast.caster()) + passives.healBonus(cast.caster(), target);
        stats.heal(cast.caster(), target, amount * (1 + bonus / 100));
    }

    private List<LivingEntity> receivers(SkillCast cast, Params params, List<LivingEntity> inherited, Location fixed) {
        Player caster = cast.caster();
        String to = params.text("to", "self");
        double radius = params.number("radius", 10);
        return switch (to) {
            case "self" -> List.of(caster);
            case "target" -> cast.target() != null ? List.of(cast.target()) : List.of(caster);
            case "hit" -> inherited;
            case "weakest" -> List.of(targets.weakestAlly(caster, radius));
            case "players" -> List.copyOf(targets.players(fixed != null ? fixed : caster.getLocation(), radius));
            case "allies" -> List.copyOf(targets.allies(caster, fixed != null ? fixed : caster.getLocation(), radius));
            case "enemies" -> limit(targets.circle(fixed != null ? fixed : caster.getLocation(), radius), params.integer("max", 0));
            case "cone" -> targets.cone(caster, params.number("range", 5), params.number("angle", 90), false);
            default -> throw new IllegalArgumentException("없는 to입니다: " + to);
        };
    }

    private void buff(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Location fixed = params.text("at", "self").equals("self") ? null : center(cast, params, origin);
        if (fixed != null) {
            showAt(params, fixed, params.number("radius", 1));
            if (moves(cast, params)) motion.shockwave(fixed, params.number("radius", 1), Tint.of(cast, params));
        }
        for (LivingEntity receiver : receivers(cast, params, inherited, fixed)) {
            applyBuffs(cast, params, receiver, params.text("id", ""));
            if (params.has("glow")) receiver.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, params.ticks("glow", 0), 0, false, false));
            if (fixed == null) bless(cast, params, receiver.getLocation(), 0.8);
        }
        playSound(params, fixed != null ? fixed : cast.caster().getLocation());
    }

    /** "효과", "효과:시간", "효과:시간:단계"를 +로 이어서 적는다. 시간을 0으로 적으면 효과의 기본 시간이다. */
    private void applyBuffs(SkillCast cast, Params params, LivingEntity target, String text) {
        for (String part : text.split("\\+")) {
            String[] fields = part.trim().split(":");
            if (fields[0].isEmpty()) continue;
            double seconds = fields.length > 1 ? cast.value(fields[1]) : params.number("time", 0);
            int tier = params.tier(fields.length > 2 ? fields[2] : params.text("tier", "tier"));
            int ticks = (int) Math.round(seconds * 20);
            try {
                boolean applied = stats.applyBuff(target, fields[0], tier, ticks, cast.caster());
                if (applied && "attack".equals(params.text("break", ""))) effects.breakOnAttack(target, fields[0], ticks > 0 ? ticks : LONGEST_BUFF_TICKS);
            } catch (IllegalArgumentException e) {
                warnOnce(cast, "RpgStat에 없는 효과입니다: " + fields[0]);
            }
        }
    }

    private void cleanse(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        List<String> only = params.has("ids") ? Arrays.asList(params.text("ids", "").split("\\+")) : null;
        for (LivingEntity receiver : receivers(cast, params, inherited, null)) {
            int left = params.integer("count", 99);
            for (BuffView view : stats.getBuffs(receiver)) {
                if (left <= 0) break;
                // 보스전 디버프는 지울 수 없다
                if (!view.harmful() || view.persistent() || only != null && !only.contains(view.id())) continue;
                if (stats.removeBuff(receiver, view.id())) left--;
            }
            bless(cast, params, receiver.getLocation(), 0.8);
        }
        playSound(params, cast.caster().getLocation());
    }

    private void stats(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        String name = params.text("stat", "");
        Stat stat = Stat.find(name);
        if (stat == null) throw new IllegalArgumentException("없는 스탯입니다: " + name);
        StatModifier modifier = params.text("add", "flat").equals("percent")
                ? StatModifier.percent(stat, params.number("amount", 0)) : StatModifier.flat(stat, params.number("amount", 0));
        for (LivingEntity receiver : receivers(cast, params, inherited, null)) {
            effects.addStat(receiver, "rpgskill:temp:" + cast.skill().id() + ":" + stat.id(), modifier, params.ticks("time", 5),
                    params.text("break", "").equals("attack"));
        }
    }

    private void healPower(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        effects.boostHealing(cast.caster(), params.number("amount", 0), params.ticks("time", 15), params.flag("once", false));
    }

    private void guard(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        if (!(cast.target() instanceof Player ally) || ally.equals(cast.caster())) {
            cast.fail();
            return;
        }
        effects.guard(ally, cast.caster(), params.number("percent", 30), params.ticks("time", 8));
        bless(cast, params, ally.getLocation(), 0.8);
        playSound(params, ally.getLocation());
    }

    private void revive(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        SkillReviveEvent event = new SkillReviveEvent(cast.caster(), params.number("range", 8), params.number("health", 30));
        Bukkit.getPluginManager().callEvent(event);
        if (!event.isHandled()) cast.fail();
        else playSound(params, cast.caster().getLocation());
    }

    // ==========================================
    // 노리는 대상
    // ==========================================

    private void taunt(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        List<LivingEntity> found = limit(targets.circle(cast.caster().getLocation(), params.number("radius", 8)), params.integer("max", 0));
        for (LivingEntity enemy : found) {
            if (enemy instanceof Mob mob) effects.taunt(mob, cast.caster(), params.ticks("time", 5));
        }
    }

    private void escape(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        for (LivingEntity enemy : targets.circle(cast.caster().getLocation(), params.number("radius", 24))) {
            if (!(enemy instanceof Mob mob) || !cast.caster().equals(mob.getTarget())) continue;
            // 넉백이 전혀 통하지 않는 적은 보스로 본다
            AttributeInstance resistance = mob.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
            if (resistance == null || resistance.getValue() < 1) effects.ignore(mob, cast.caster(), IGNORE_TICKS);
        }
    }

    // ==========================================
    // 이동
    // ==========================================

    private void dash(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Player caster = cast.caster();
        double distance = params.number("distance", 0);
        double up = params.number("up", 0);
        if (params.text("to", "").equals("target")) {
            if (cast.target() == null || cast.target().equals(caster)) return;
            rush(caster, cast.target().getLocation());
        } else {
            caster.setVelocity(facing(caster).multiply(speedFor(distance)).setY(up > 0 ? jumpSpeed(up) : 0.25));
        }
        if (params.has("nofall")) effects.preventFall(caster, params.ticks("nofall", 5));
        playSound(params, caster.getLocation());
        showAt(params, caster.getLocation(), 0.6);
        if (!cast.passive()) motion.follow(caster, 8, Tint.of(cast, params));
    }

    /** 정한 자리의 바로 앞까지 뛰어간다. */
    private static void rush(Player caster, Location goal) {
        Vector path = goal.toVector().subtract(caster.getLocation().toVector()).setY(0);
        double distance = path.length() - 1.5;
        if (distance > 0) caster.setVelocity(path.normalize().multiply(speedFor(distance)).setY(0.25));
    }

    /** 위아래를 뺀 바라보는 방향. 길이는 1이다. */
    private static Vector facing(Player player) {
        double yaw = Math.toRadians(player.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    private static Location hand(Player player) {
        return player.getEyeLocation().subtract(0, 0.4, 0);
    }

    /** 겨눈 자리로 뛰어내린다. */
    private void leap(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Player caster = cast.caster();
        Location goal = targets.aimedGround(caster, params.number("range", 10));
        Vector path = goal.toVector().subtract(caster.getLocation().toVector());
        double flight = Math.max(8, params.number("flight", 14)); // 공중에 있는 틱
        // 공기 저항 때문에 뒤로 갈수록 느려지는 만큼 처음에 더 빠르게 뛴다
        double drag = (1 - Math.pow(0.91, flight)) / (1 - 0.91);
        caster.setVelocity(new Vector(path.getX() / drag, Math.min(1.2, path.getY() / flight + GRAVITY * flight / 2), path.getZ() / drag));
        effects.preventFall(caster, 100);
        motion.shockwave(caster.getLocation(), 1.5, Tint.of(cast, params));
        motion.follow(caster, (int) Math.min(30, flight), Tint.of(cast, params));
        playSound(params, caster.getLocation());
    }

    private void blink(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Player caster = cast.caster();
        Location start = caster.getLocation();
        Vector direction = caster.getEyeLocation().getDirection();
        double distance = params.number("distance", 8);
        RayTraceResult wall = caster.getWorld().rayTraceBlocks(caster.getEyeLocation(), direction, distance, FluidCollisionMode.NEVER, true);
        if (wall != null) distance = wall.getHitPosition().distance(caster.getEyeLocation().toVector());
        for (double step = distance; step >= 1; step -= 0.5) {
            Location spot = start.clone().add(direction.clone().multiply(step));
            if (!isFree(spot)) continue;
            showAt(params, start, 0.8);
            caster.teleport(spot);
            caster.setFallDistance(0);
            showAt(params, spot, 0.8);
            motion.gather(start.clone().add(0, 1, 0), Tint.of(cast, params));
            motion.aura(spot, Tint.of(cast, params));
            playSound(params, spot);
            return;
        }
        cast.fail();
    }

    private static boolean isFree(Location feet) {
        Block block = feet.getBlock();
        return block.isPassable() && block.getRelative(0, 1, 0).isPassable()
                && feet.getWorld().getWorldBorder().isInside(feet);
    }

    private void hook(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Player caster = cast.caster();
        Location eye = caster.getEyeLocation();
        RayTraceResult result = caster.getWorld().rayTraceBlocks(eye, eye.getDirection(), params.number("range", 12), FluidCollisionMode.NEVER, true);
        if (result == null) {
            cast.fail();
            return;
        }
        Vector path = result.getHitPosition().subtract(caster.getLocation().toVector());
        double length = path.length();
        caster.setVelocity(path.normalize().multiply(Math.min(2.2, speedFor(length) * 1.1)).add(new Vector(0, 0.3, 0)));
        effects.preventFall(caster, 80);
        playSound(params, caster.getLocation());
        drawLine(params, eye, result.getHitPosition().toLocation(caster.getWorld()));
    }

    private void dodge(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        int count = params.integer("count", 0);
        if (count > 0) effects.evade(cast.caster(), count, params.ticks("time", 10));
        else effects.dodge(cast.caster(), params.ticks("time", 0.5));
        playSound(params, cast.caster().getLocation());
    }

    /** 발이 거의 땅에 닿은 채로 이만큼 가려면 필요한 속도. 땅의 마찰에 따라 조금 달라진다. */
    private static double speedFor(double distance) {
        return Math.clamp(distance / 5.5, -2.5, 2.5);
    }

    /** 이만큼 뛰어오르려면 필요한 속도. */
    private static double jumpSpeed(double height) {
        return Math.sqrt(2 * GRAVITY * height) * 1.1;
    }

    // ==========================================
    // 준비 동작
    // ==========================================

    /** 정한 시간 동안 멈춰 있어야 다음 스킬이 나간다. */
    private void channel(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Player caster = cast.caster();
        Location start = caster.getLocation();
        int time = params.ticks("time", 2);
        String next = params.text("skill", "");
        boolean stopOnHurt = params.flag("hurt", true);
        new BukkitRunnable() {
            private int age;
            private double health = caster.getHealth();

            @Override
            public void run() {
                age += 2;
                boolean moved = !caster.getWorld().equals(start.getWorld()) || caster.getLocation().distanceSquared(start) > 0.25;
                boolean hurt = stopOnHurt && caster.getHealth() < health - 0.01;
                health = caster.getHealth();
                if (!cast.active() || moved || hurt) {
                    cancel();
                    if (cast.active()) caster.sendMessage("§c[스킬] 시전이 끊겼습니다: " + cast.skill().name());
                    return;
                }
                if (age % 10 == 0) {
                    showAt(params, caster.getLocation(), 0.8);
                    motion.gather(caster.getLocation().add(0, 1, 0), Tint.of(cast, params));
                }
                if (age < time) return;
                cancel();
                engine.run(cast, next);
            }
        }.runTaskTimer(plugin, 2, 2);
    }

    // ==========================================
    // 자리와 보이는 효과
    // ==========================================

    private void effect(SkillCast cast, Params params, List<LivingEntity> inherited, Location origin) {
        Location center = center(cast, params, origin);
        showAt(params, center, params.number("radius", 1));
        if (moves(cast, params)) motion.shockwave(center, params.number("radius", 1), Tint.of(cast, params));
        playSound(params, center);
    }

    private Location center(SkillCast cast, Params params, Location origin) {
        String at = params.text("at", "self");
        return switch (at) {
            case "self" -> cast.caster().getLocation();
            case "aim" -> targets.aimedGround(cast.caster(), params.number("range", 20));
            case "target" -> (cast.target() != null ? cast.target() : cast.caster()).getLocation();
            case "origin" -> origin != null ? origin.clone() : cast.caster().getLocation();
            default -> throw new IllegalArgumentException("없는 at입니다: " + at);
        };
    }

    /** @param turn 여러 번 때리는 스킬의 몇 번째 타격인지. 베는 쪽을 번갈아 바꾼다 */
    private void show(SkillCast cast, Params params, Location fixed, List<LivingEntity> victims, int turn) {
        Player caster = cast.caster();
        Location sound = fixed != null ? fixed : caster.getLocation();
        switch (params.text("shape", "aim")) {
            case "circle" -> {
                double radius = params.number("radius", 4);
                Location center = fixed != null ? fixed : caster.getLocation();
                showAt(params, center, radius);
                if (moves(cast, params)) {
                    Color color = Tint.of(cast, params);
                    motion.shockwave(center, radius, color);
                    if (fixed != null) motion.rain(center, radius, color);
                    else if (cast.skill().kind() == DamageKind.PHYSICAL) motion.slash(caster, Math.min(radius, 3.5), 360, 0, turn % 2 == 0, color, 4);
                }
            }
            case "cone" -> {
                double range = params.number("range", 5);
                double angle = params.number("angle", 90);
                drawCone(params, caster, range, angle);
                if (moves(cast, params)) {
                    // 가까운 곳은 베고, 무기가 닿지 않는 곳까지 물결이 퍼진다
                    if (cast.skill().kind() == DamageKind.PHYSICAL && range <= SLASH_RANGE) {
                        motion.slash(caster, Math.min(range, SWING_RADIUS), Math.min(180, angle + 40), turn % 2 == 0 ? 25 : -25, turn % 2 == 0, Tint.of(cast, params), 3);
                    }
                    if (cast.skill().kind() != DamageKind.PHYSICAL || range > SWING_RADIUS) motion.wave(caster, range, angle, Tint.of(cast, params));
                }
            }
            case "line" -> {
                Location from = hand(caster);
                Location to = from.clone().add(from.getDirection().multiply(params.number("range", 5)));
                drawLine(params, from, to);
                if (moves(cast, params)) {
                    motion.spiral(from, to, Math.clamp(params.number("radius", 1) * 0.5, 0.25, 0.9), Tint.of(cast, params));
                    motion.hoop(from.clone().add(from.getDirection()), from.getDirection(), 0.1, 1, 14, Tint.of(cast, params), 7);
                }
            }
            default -> {
                for (LivingEntity victim : victims) strikeMark(cast, params, hand(caster), victim);
                if (!victims.isEmpty()) sound = victims.getFirst().getLocation();
                if (!victims.isEmpty() && moves(cast, params) && !params.flag("beam", false) && cast.skill().kind() == DamageKind.PHYSICAL
                        && sound.distanceSquared(caster.getLocation()) <= SLASH_RANGE * SLASH_RANGE) {
                    motion.slash(caster, SWING_RADIUS, 150, turn % 2 == 0 ? 40 : -40, turn % 2 == 0, Tint.of(cast, params), 3);
                }
            }
        }
        playSound(params, sound);
    }

    /** 고른 적 한 명을 맞힌 자리. 이어진 줄이 있으면 먼 공격이고, 없으면 베거나 터진다. */
    private void strikeMark(SkillCast cast, Params params, Location from, LivingEntity victim) {
        Location center = Targets.center(victim);
        boolean beam = params.flag("beam", false);
        if (beam) drawLine(params, from, center);
        burst(params, center);
        if (!moves(cast, params)) return;
        Color color = Tint.of(cast, params);
        if (beam) motion.spiral(from, center, 0.2, color);
        if (!beam && cast.skill().kind() == DamageKind.PHYSICAL) {
            motion.cross(center, center.toVector().subtract(from.toVector()).setY(0), 1.4, color);
        } else motion.spark(center, 1.4, color);
    }

    /** 움직이는 그림을 함께 그릴지. 패시브가 저절로 발동한 것과 입자를 적지 않은 부품은 조용히 넘어간다. */
    private static boolean moves(SkillCast cast, Params params) {
        return !cast.passive() && params.has("particle");
    }

    /** 버프, 회복, 정화를 받은 자리. */
    private void bless(SkillCast cast, Params params, Location feet, double radius) {
        showAt(params, feet, radius);
        if (moves(cast, params)) motion.aura(feet, Tint.of(cast, params));
    }

    private Particle particle(Params params) {
        String name = params.text("particle", null);
        if (name == null) return null;
        try {
            Particle particle = Particle.valueOf(name.toUpperCase(Locale.ROOT));
            if (particle.getDataType() == Void.class) return particle;
        } catch (IllegalArgumentException e) {
            // 아래에서 알린다
        }
        if (warned.add("particle:" + name)) plugin.getLogger().warning("쓸 수 없는 입자입니다: " + name);
        return null;
    }

    /** 바닥에 원을 그린다. */
    private void showAt(Params params, Location center, double radius) {
        Particle particle = particle(params);
        if (particle == null) return;
        World world = center.getWorld();
        int points = (int) Math.clamp(radius * 8, 8, 64);
        for (int i = 0; i < points; i++) {
            double angle = 2 * Math.PI * i / points;
            // 바깥 테두리와 안쪽을 번갈아 채운다
            double distance = i % 2 == 0 ? radius : radius * 0.55;
            world.spawnParticle(particle, center.getX() + Math.cos(angle) * distance, center.getY() + 0.3,
                    center.getZ() + Math.sin(angle) * distance, 1, 0.1, 0.1, 0.1, 0.02);
        }
    }

    private void burst(Params params, Location center) {
        Particle particle = particle(params);
        if (particle != null) center.getWorld().spawnParticle(particle, center, 12, 0.35, 0.45, 0.35, 0.05);
    }

    private void drawLine(Params params, Location from, Location to) {
        Particle particle = particle(params);
        if (particle == null) return;
        Vector path = to.toVector().subtract(from.toVector());
        int points = (int) Math.clamp(path.length() * 2, 1, 64);
        for (int i = 1; i <= points; i++) {
            Location point = from.clone().add(path.clone().multiply((double) i / points));
            from.getWorld().spawnParticle(particle, point, 1, 0.05, 0.05, 0.05, 0.01);
        }
    }

    private void drawCone(Params params, Player caster, double range, double angle) {
        Particle particle = particle(params);
        if (particle == null) return;
        Location from = caster.getLocation().add(0, 1, 0);
        Vector direction = facing(caster);
        for (double distance = 1.5; distance <= range; distance += 1.5) {
            int points = (int) Math.max(3, distance * Math.toRadians(angle));
            for (int i = 0; i <= points; i++) {
                Vector side = direction.clone().rotateAroundY(Math.toRadians(angle * ((double) i / points - 0.5)));
                from.getWorld().spawnParticle(particle, from.clone().add(side.multiply(distance)), 1, 0.05, 0.05, 0.05, 0.01);
            }
        }
    }

    private void playSound(Params params, Location at) {
        String sound = params.text("sound", null);
        if (sound != null) at.getWorld().playSound(at, sound, SoundCategory.PLAYERS, 1, (float) params.number("pitch", 1));
    }

    // ==========================================

    private void later(SkillCast cast, int ticks, Runnable task) {
        Runnable guarded = () -> {
            if (!cast.active()) return;
            try {
                task.run();
            } catch (IllegalArgumentException e) {
                warnOnce(cast, e.getMessage());
            }
        };
        if (ticks <= 0) guarded.run();
        else Bukkit.getScheduler().runTaskLater(plugin, guarded, ticks);
    }

    /** 잘못 적은 스킬을 쓸 때마다 로그가 쌓이지 않게 한 번만 알린다. */
    public void warnOnce(SkillCast cast, String message) {
        if (warned.add(cast.skill().id() + ":" + message)) plugin.getLogger().warning(cast.skill().id() + " 스킬: " + message);
    }
}
