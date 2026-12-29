package org.rpg.rpgDungeon.boss;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.persistence.PersistentDataType;
import org.rpg.rpgDungeon.boss.gimmick.GimmickPlay;
import org.rpg.rpgDungeon.content.Boss;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.content.Move;
import org.rpg.rpgDungeon.content.Settings;
import org.rpg.rpgDungeon.content.Step;
import org.rpg.rpgDungeon.look.Looks;
import org.rpg.rpgDungeon.run.Arena;
import org.rpg.rpgDungeon.run.Stage;
import org.rpg.rpgDungeon.run.Text;
import org.rpg.rpgMob.api.EffectArea;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** 보스와의 싸움. 공격과 스킬을 차례로 쓰고, 정한 체력마다 기믹을 한다. */
public final class BossFight implements Stage {

    /** 체력바를 여기서 따로 보여 준다는 표시. RpgHud가 같은 체력을 두 번 그리지 않는다. */
    private static final NamespacedKey OWN_BAR = new NamespacedKey("rpghud", "own_bar");
    private static final int BAR_TICKS = 5;
    private static final int TARGET_TICKS = 10;
    /** 몸의 너비에 더해 이펙트를 그리는 반지름. */
    private static final double BODY_MARGIN = 1.5;
    /** 불렀을 때 바로 때리지 않는 시간(틱). */
    private static final int FIRST_ATTACK = 60;
    private static final double REACH = 2;
    private static final double SUMMON_DISTANCE = 4;

    private final Arena arena;
    private final Boss boss;
    private final Settings.Gimmicks settings;
    private final Looks looks;
    /** 파티가 끈 불씨의 종류. 이 수에 따라 쓰지 않는 패턴이 있다. */
    private final int embers;
    private final List<Boss.Gate> gates;

    private LivingEntity entity;
    private int time;
    private boolean killed;
    private boolean frozen;
    private boolean hidden;
    private boolean resting;
    /** 쓰러져 있는 남은 시간. */
    private int stunned;
    /** 지금 주고 있는 피해의 이름. */
    private String striking;

    private final List<Cast> casts = new ArrayList<>();
    private final List<Pool> pools = new ArrayList<>();
    /** 부수면 보스가 멈추는 물체와 멈추는 시간. */
    private final Map<UUID, Integer> husks = new HashMap<>();
    private final Map<UUID, String> summoned = new HashMap<>();
    private final Set<Boss.Call> called = new HashSet<>();
    private int attackIn = FIRST_ATTACK;
    private int attackIndex;
    private int skillIn;
    private int enrageIn;
    private boolean enraged;

    private BossBar gimmickBar;
    /** 지금 하는 기믹. 없으면 null. */
    private GimmickPlay gimmick;
    private int gate;
    private int fails;
    /** 실패한 기믹이 다시 나오기까지. */
    private int retryIn;

    public BossFight(Arena arena, Boss boss) {
        this.arena = arena;
        this.boss = boss;
        this.settings = arena.settings().gimmicks();
        this.looks = new Looks(arena.services().mobs());
        this.embers = arena.services().quests().countEmbers(arena.online());
        this.gates = boss.gates().stream().filter(gate -> isUsed(gate.gimmick().embers())).toList();
        this.skillIn = nextSkill();
    }

    private boolean isUsed(int neededEmbers) {
        return neededEmbers == 0 || embers < neededEmbers;
    }

    // ==========================================
    // 시작과 끝
    // ==========================================

    @Override
    public boolean start() {
        entity = arena.spawn(boss.mob(), arena.center(), boss.level(), healthScale() * boss.health());
        if (entity == null) return false;
        entity.getPersistentDataContainer().set(OWN_BAR, PersistentDataType.BYTE, (byte) 1);
        show(boss.look(), Looks.Phase.SPAWN, 0);
        arena.title("§c" + boss.fullName(), "", 40);
        arena.bar().setColor(BarColor.RED);
        arena.bar().setVisible(true);
        updateBar();
        return true;
    }

    /** 싸움을 시작할 때의 인원에 따른 체력 배율. 부하와 허물에도 곱한다. */
    private double healthScale() {
        return arena.settings().healthFor(arena.players()) * (arena.players() <= 1 ? boss.soloHealth() : 1);
    }

    @Override
    public void stop() {
        endGimmick();
        casts.forEach(Cast::stop);
        casts.clear();
        pools.forEach(Pool::remove);
        pools.clear();
    }

    /** 싸울 사람이 없는 동안 멈춘다. 다음에 {@link #tick}을 부르면 이어서 싸운다. */
    public void rest() {
        stop();
        setFrozen(true);
        resting = true;
    }

    public boolean isResting() {
        return resting;
    }

    /** 보스의 둘레에 이펙트를 보여 준다. */
    private void show(String look, Looks.Phase phase, int ticks) {
        looks.play(entity, look, phase, EffectArea.circle(entity.getLocation(), entity.getWidth() / 2 + BODY_MARGIN, ticks));
    }

    /** 이어지는 동안 매 틱 부른다. */
    private void keepShowing(String look, Looks.Phase phase) {
        if (time % phase.every() == 0) show(look, phase, phase.every());
    }

    @Override
    public void died(LivingEntity dead) {
        if (dead.equals(entity)) {
            killed = true;
            arena.setFinisher(dead.getKiller());
            show(boss.look(), Looks.Phase.DEATH, 0);
            arena.setChestPlace(Ground.findOr(arena, dead.getLocation(), arena.center()));
        }
        summoned.remove(dead.getUniqueId());
        Integer stun = husks.remove(dead.getUniqueId());
        if (stun != null) stun(stun);
    }

    // ==========================================
    // 매 틱
    // ==========================================

    @Override
    public boolean tick() {
        if (killed) return true;
        if (!entity.isValid()) {
            arena.fail(boss.name() + "이(가) 사라졌습니다.");
            return false;
        }
        resting = false;
        time++;
        if (time % BAR_TICKS == 0) updateBar();
        if (time % TARGET_TICKS == 0) chooseTarget();
        pools.removeIf(Pool::tick);
        tickPhase();
        updateFrozen();
        return false;
    }

    private void tickPhase() {
        attackIn--;
        skillIn--;
        if (stunned > 0) {
            stunned--;
            keepShowing(boss.look(), Looks.Phase.STUN);
            return;
        }
        if (enraged && !hidden) keepShowing(boss.look(), Looks.Phase.RAGE);
        if (gimmick != null) {
            tickGimmick();
            if (gimmick == null || gimmick.isStill()) return;
        } else if (gate < gates.size() && (retryIn > 0 ? --retryIn == 0 : percent() <= gates.get(gate).at() + 0.01)) {
            beginGimmick();
            return;
        }
        checkCalls();
        tickCasts();
    }

    private void updateFrozen() {
        boolean now = stunned > 0 || gimmick != null && gimmick.isStill() || casts.stream().anyMatch(Cast::rooted);
        if (now != frozen) setFrozen(now);
    }

    private void setFrozen(boolean now) {
        frozen = now;
        if (entity instanceof Mob mob) mob.setAware(!frozen);
    }

    private void updateBar() {
        double percent = percent();
        arena.bar().setProgress(Math.clamp(percent / 100, 0, 1));
        arena.bar().setTitle("§c" + boss.fullName() + " §f" + (int) Math.ceil(percent) + "% §7" + number(entity.getHealth()) + "/" + number(maxHealth())
                + (stunned > 0 ? " §e쓰러짐 " + Text.seconds(stunned) + "초" : enraged ? " §4발악" : ""));
    }

    private static String number(double health) {
        return String.format("%,d", (long) Math.ceil(health));
    }

    private double percent() {
        return entity.getHealth() / maxHealth() * 100;
    }

    private double maxHealth() {
        return entity.getAttribute(Attribute.MAX_HEALTH).getValue();
    }

    /** 쓰러진 사람을 노리거나 멍하니 서 있지 않게 한다. */
    private void chooseTarget() {
        if (!(entity instanceof Mob mob)) return;
        if (mob.getTarget() instanceof Player player && isTarget(player)) return;
        mob.setTarget(nearest());
    }

    private boolean isTarget(Player player) {
        return arena.member(player) != null && arena.member(player).standing();
    }

    private Player nearest() {
        return arena.standing().stream().filter(player -> player.getWorld().equals(entity.getWorld()))
                .min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(entity.getLocation()))).orElse(null);
    }

    /** 노리는 유저. 서 있는 사람이 없으면 null. */
    Player target() {
        return entity instanceof Mob mob && mob.getTarget() instanceof Player player && isTarget(player) ? player : nearest();
    }

    // ==========================================
    // 공격, 스킬, 발악
    // ==========================================

    private void tickCasts() {
        casts.removeIf(Cast::tick);
        if (!casts.isEmpty() || hidden) return;
        if (enraged && boss.enrage().repeat() > 0 && --enrageIn <= 0) {
            enrageIn = boss.enrage().repeat();
            castAll(boss.enrage().start());
        } else if (skillIn <= 0) {
            castSkill();
        } else if (attackIn <= 0) {
            castAttack();
        }
    }

    private void castSkill() {
        skillIn = nextSkill();
        List<Move> skills = usable(enraged && !boss.enrage().skills().isEmpty() ? boss.enrage().skills() : boss.skills());
        if (!skills.isEmpty()) cast(skills.get(ThreadLocalRandom.current().nextInt(skills.size())));
    }

    private void castAttack() {
        List<Move> attacks = usable(boss.attacks());
        if (attacks.isEmpty()) return;
        Move next = attacks.get(attackIndex % attacks.size());
        if (!isInReach(next)) return;
        attackIndex++;
        attackIn = (int) (boss.attackEvery() * haste());
        cast(next);
    }

    /** 앞을 때리는 공격은 닿을 만큼 가까울 때만 쓴다. */
    private boolean isInReach(Move move) {
        if (!(move.steps().getFirst() instanceof Step.Hit hit) || hit.aim() != Step.Aim.BOSS) return true;
        Player target = target();
        return target != null && target.getLocation().distance(entity.getLocation()) <= hit.strike().range() + REACH;
    }

    private List<Move> usable(List<Move> moves) {
        return moves.stream().filter(move -> isUsed(move.embers())).toList();
    }

    private int nextSkill() {
        return (int) (ThreadLocalRandom.current().nextInt(boss.skillMin(), boss.skillMax() + 1) * haste());
    }

    private double haste() {
        return enraged ? boss.enrage().haste() : 1;
    }

    private void cast(Move move) {
        casts.add(new Cast(this, move));
    }

    private void castAll(List<Move> moves) {
        usable(moves).forEach(this::cast);
    }

    private void checkCalls() {
        for (Boss.Call call : boss.calls()) {
            if (percent() <= call.at() && isUsed(call.move().embers()) && called.add(call)) {
                arena.broadcast("§c" + boss.name() + "§f: " + call.move().name());
                cast(call.move());
            }
        }
        if (boss.enrage() != null && !enraged && percent() <= boss.enrage().at()) enrage();
    }

    private void enrage() {
        enraged = true;
        enrageIn = boss.enrage().repeat();
        AttributeInstance speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) {
            speed.addModifier(new AttributeModifier(new NamespacedKey(arena.services().plugin(), "enrage"), boss.enrage().speed() - 1,
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
        }
        arena.title("§4" + boss.name(), "§c발악하기 시작했습니다", 40);
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.8f, 1.2f);
        show(boss.look(), Looks.Phase.ENRAGE, 0);
        castAll(boss.enrage().start());
    }

    /** 잠시 쓰러뜨린다. 그동안 더 큰 피해를 받는다. */
    public void stun(int ticks) {
        stunned = Math.max(stunned, ticks);
        casts.forEach(Cast::stop);
        casts.clear();
        arena.title("§e" + boss.name() + "이(가) 쓰러졌습니다", "§f" + Text.time(ticks) + " 동안 더 큰 피해를 줍니다", 40);
        entity.getWorld().playSound(entity.getLocation(), Sound.ITEM_SHIELD_BREAK, 1, 0.7f);
    }

    // ==========================================
    // 동작이 쓰는 것
    // ==========================================

    public Arena arena() {
        return arena;
    }

    public LivingEntity entity() {
        return entity;
    }

    public Looks looks() {
        return looks;
    }

    /**
     * 유저의 최대 체력에 비례하는 피해를 준다. 방어력으로 줄어든다.
     *
     * @param effects 맞았을 때의 고유 효과가 발동하는지
     * @return 피해가 들어갔으면 true
     */
    public boolean hurt(Player player, double percent, DamageKind kind, String name, boolean effects) {
        if (percent <= 0) return true;
        double amount = player.getAttribute(Attribute.MAX_HEALTH).getValue() * percent / 100;
        String before = striking;
        striking = boss.name() + "의 " + name;
        try {
            return arena.services().stats().dealDamage(entity, player, new DamageRequest(kind, 1, amount, false, effects, false));
        } finally {
            striking = before;
        }
    }

    void apply(Step.Effect effect, LivingEntity target) {
        if (effect != null && !target.isDead()) arena.services().stats().applyBuff(target, effect.buff(), effect.tier(), effect.ticks(), entity);
    }

    void addPool(Pool pool) {
        pools.add(pool);
    }

    void summon(Step.Summon summon, String look) {
        long alive = summoned.values().stream().filter(summon.mob()::equals).count();
        int count = (int) Math.min(summon.count(), summon.max() - alive);
        for (Location place : Ground.ring(arena, entity.getLocation(), Math.max(0, count), SUMMON_DISTANCE)) {
            LivingEntity mob = arena.spawn(summon.mob(), place, boss.level(), healthScale());
            if (mob == null) continue;
            summoned.put(mob.getUniqueId(), summon.mob());
            looks.play(entity, look, Looks.Phase.SUMMON, EffectArea.circle(place, 1, 0));
        }
    }

    /** 앞에 남긴 것을 부수기 전에는 더 남기지 않는다. */
    void leaveHusk(Step.Husk husk) {
        if (!husks.isEmpty()) return;
        LivingEntity left = arena.spawn(husk.mob(), Ground.findOr(arena, entity.getLocation(), arena.center()), boss.level(), healthScale());
        if (left == null) return;
        left.setAI(false);
        left.setGlowing(true);
        husks.put(left.getUniqueId(), husk.stun());
        arena.broadcast("§e빛나는 것을 부수면 " + boss.name() + "이(가) 멈춥니다.");
    }

    /** 땅속에 숨은 동안에는 보이지도 맞지도 않는다. */
    void setHidden(boolean hidden) {
        this.hidden = hidden;
        entity.setInvisible(hidden);
        entity.setSilent(hidden);
    }

    // ==========================================
    // 기믹
    // ==========================================

    private void beginGimmick() {
        casts.forEach(Cast::stop);
        casts.clear();
        Gimmick next = gates.get(gate).gimmick();
        gimmick = GimmickPlay.create(this, next);
        gimmickBar = Bukkit.createBossBar("", BarColor.YELLOW, BarStyle.SOLID);
        gimmick.begin();
        arena.title("§6" + next.name(), "§f" + gimmick.help(), 60);
        arena.broadcast("§6" + next.name() + "§f: " + gimmick.help());
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.4f);
        show(next.look(), Looks.Phase.START, next.warn());
    }

    private void tickGimmick() {
        // 혼자 남으면 할 수 없는 기믹이 있어 버티기로 바꾼다
        if (gimmick.needsPartner() && arena.standing().size() == 1) {
            Gimmick definition = gimmick.definition();
            gimmick.end();
            gimmick = GimmickPlay.endure(this, definition);
            gimmick.begin();
            arena.title("§6" + definition.name(), "§f" + gimmick.help(), 40);
        }
        keepShowing(gimmick.definition().look(), Looks.Phase.LOOP);
        arena.updateViewers(gimmickBar);
        GimmickPlay.Result result = gimmick.tick();
        gimmickBar.setTitle("§6" + gimmick.definition().name() + " §f" + gimmick.status());
        gimmickBar.setProgress(gimmick.progress());
        if (result != GimmickPlay.Result.GOING) finishGimmick(result == GimmickPlay.Result.DONE);
    }

    @Override
    public boolean finishGimmick(boolean success) {
        if (gimmick == null) return false;
        Gimmick definition = gimmick.definition();
        endGimmick();
        show(definition.look(), success ? Looks.Phase.DONE : Looks.Phase.FAIL, 0);
        if (success) {
            passGate();
            stun(settings.stunTime());
            return true;
        }
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1, 0.6f);
        for (Player player : arena.standing()) hurt(player, definition.percent(), DamageKind.PHYSICAL, definition.name(), true);
        if (++fails >= settings.maxFails()) {
            passGate();
            arena.broadcast("§7" + boss.name() + "이(가) 지쳐서 더 막지 못합니다. 이제 체력을 더 깎을 수 있습니다.");
        } else {
            retryIn = Math.max(1, settings.retryTime());
            arena.broadcast("§c실패했습니다. §f" + Text.time(retryIn) + " 뒤에 다시 시작합니다.");
        }
        return true;
    }

    private void passGate() {
        gate++;
        fails = 0;
        retryIn = 0;
    }

    private void endGimmick() {
        if (gimmick != null) gimmick.end();
        gimmick = null;
        if (gimmickBar != null) gimmickBar.removeAll();
        gimmickBar = null;
    }

    @Override
    public boolean click(Player player, Block block) {
        return gimmick != null && gimmick.click(player, block);
    }

    @Override
    public boolean touch(Player player, Entity touched) {
        return gimmick != null && gimmick.touch(player, touched);
    }

    // ==========================================
    // 피해
    // ==========================================

    /** 기믹을 할 때까지 정한 체력 아래로 내려가지 않는다(P5). */
    @Override
    public double limitDamage(LivingEntity victim, double damage) {
        if (!victim.equals(entity)) return damage;
        if (hidden || gimmick != null && gimmick.isGuarded()) return 0;
        if (gate >= gates.size()) return damage;
        double floor = maxHealth() * gates.get(gate).at() / 100;
        return Math.clamp(entity.getHealth() - floor, 0, damage);
    }

    @Override
    public double damageTaken(LivingEntity victim) {
        return victim.equals(entity) && stunned > 0 ? 1 + settings.stunDamage() / 100 : 1;
    }

    @Override
    public boolean blocksBasicAttack(Entity attacker) {
        return attacker.equals(entity) || husks.containsKey(attacker.getUniqueId());
    }

    @Override
    public String striking() {
        return striking;
    }

    @Override
    public boolean setHealth(double percent) {
        entity.setHealth(Math.max(1, maxHealth() * percent / 100));
        updateBar();
        return true;
    }
}
