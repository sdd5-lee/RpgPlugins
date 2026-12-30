package org.rpg.rpgSkill.player;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgSkill.api.RpgSkillApi;
import org.rpg.rpgSkill.api.SkillCastEvent;
import org.rpg.rpgSkill.api.SkillLearnEvent;
import org.rpg.rpgSkill.cast.SkillCast;
import org.rpg.rpgSkill.cast.SkillEngine;
import org.rpg.rpgSkill.cast.Targets;
import org.rpg.rpgSkill.link.ItemLink;
import org.rpg.rpgSkill.skill.PassiveEffect;
import org.rpg.rpgSkill.skill.SkillCategory;
import org.rpg.rpgSkill.skill.SkillDefinition;
import org.rpg.rpgSkill.skill.SkillRegistry;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** 배우기, 포인트, 장착, 시전을 관리한다. 메인 스레드에서만 쓴다. */
public final class SkillService implements RpgSkillApi {

    public static final int SLOTS = 6;
    /** 장착한 스킬의 첫 핫바 칸. 유저에게는 3번으로 보인다. */
    public static final int FIRST_HOTBAR_SLOT = 2;
    public static final int WEAPON_SLOT = 0;
    private static final double ABILITY_RANGE = 10;
    private static final String MODULE = "rpgskill";
    /** 침묵 중에 쓸 수 있는 스킬도 기절 중에는 쓸 수 없다. */
    private static final String STUN = "stun";
    /** 한 번 더 나가는 스킬이 처음 것과 겹쳐 보이지 않게 두는 틈(틱). */
    private static final long ECHO_DELAY = 8;

    private final Plugin plugin;
    private final RpgCoreApi core;
    private final RpgStatApi stats;
    private Settings settings;
    private final Targets targets;
    private final ItemLink items;
    private final Map<UUID, SkillData> players = new HashMap<>();
    /** 조건을 읽은 스킬. 조건이 잘못된 스킬은 들어 있지 않아 쓸 수 없다. */
    private final Map<String, ConditionSet> conditions = new HashMap<>();
    private final Map<String, ConditionSet> castConditions = new HashMap<>();
    private SkillRegistry registry;
    private SkillEngine engine = SkillEngine.NONE;
    private BiPredicate<Player, ItemStack> weaponCheck;
    /** 장착이나 레벨이 바뀌었을 때 핫바의 아이콘을 다시 그린다. */
    private Consumer<Player> onChange = player -> { };

    public SkillService(Plugin plugin, RpgCoreApi core, RpgStatApi stats, Targets targets, ItemLink items) {
        this.plugin = plugin;
        this.core = core;
        this.stats = stats;
        this.targets = targets;
        this.items = items;
    }

    public void setEngine(SkillEngine engine) {
        this.engine = engine;
    }

    public void setChangeListener(Consumer<Player> listener) {
        onChange = listener;
    }

    public SkillRegistry registry() {
        return registry;
    }

    public RpgCoreApi core() {
        return core;
    }

    /** 다른 모듈이 조건과 보상에서 스킬의 이름을 찾을 수 있게 먼저 넣는다. {@link #prepare} 전까지는 모든 스킬이 잠겨 있다. */
    public void start(Settings settings, SkillRegistry registry) {
        this.settings = settings;
        this.registry = registry;
    }

    /**
     * 스킬의 조건까지 읽고 검사한다. 다른 모듈이 조건을 모두 등록한 뒤에 부른다.
     *
     * @param problems 조건을 읽지 못한 스킬의 id와 이유를 받는다. 그 스킬은 잠긴다
     * @return 실행하면 설정을 바꾸고 접속한 유저에게 적용한다
     */
    public Runnable prepare(Settings nextSettings, SkillRegistry next, BiConsumer<String, String> problems) {
        Map<String, ConditionSet> own = new HashMap<>();
        Map<String, ConditionSet> cast = new HashMap<>();
        SkillRegistry current = registry;
        registry = next; // 새로 넣은 스킬을 조건에서 바로 쓸 수 있게 읽는 동안만 바꾼다
        try {
            for (SkillDefinition skill : next.all()) {
                try {
                    ConditionSet castSet = parse(skill.castConditions());
                    own.put(skill.id(), parse(skill.conditions()));
                    cast.put(skill.id(), castSet);
                } catch (IllegalArgumentException e) {
                    problems.accept(skill.id(), e.getMessage());
                }
            }
        } finally {
            registry = current;
        }
        return () -> {
            settings = nextSettings;
            registry = next;
            conditions.clear();
            conditions.putAll(own);
            castConditions.clear();
            castConditions.putAll(cast);
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (isLoaded(player)) refresh(player);
            }
        };
    }

    private ConditionSet parse(List<Map<?, ?>> raw) {
        return raw.isEmpty() ? new ConditionSet(List.of()) : core.parseConditions(raw);
    }

    // ==========================================
    // 접속과 종료
    // ==========================================

    public boolean isLoaded(Player player) {
        return players.containsKey(player.getUniqueId());
    }

    public void join(Player player) {
        players.put(player.getUniqueId(), new SkillData(core.getData(player, MODULE)));
        refresh(player);
    }

    public void quit(Player player) {
        SkillData data = players.get(player.getUniqueId());
        if (data == null) return;
        data.life++;
        data.store();
        data.storeCooldowns(System.currentTimeMillis());
        core.markChanged(player);
        data.passiveSources.forEach(source -> stats.removeSource(player, source));
        players.remove(player.getUniqueId());
    }

    /** 남은 타격을 멈춘다. */
    public void endCasts(Player player) {
        SkillData data = players.get(player.getUniqueId());
        if (data != null) data.life++;
    }

    private SkillData data(Player player) {
        SkillData data = players.get(player.getUniqueId());
        if (data == null) throw new IllegalStateException("스킬을 아직 불러오지 않은 유저입니다: " + player.getName());
        return data;
    }

    private void changed(Player player, SkillData data) {
        data.store();
        core.markChanged(player);
        refresh(player);
    }

    /** 쓸 수 있는 스킬을 다시 확인하고 패시브를 적용한다. 레벨과 직업이 바뀐 것을 알려 주는 공통 이벤트가 없어 1초마다 부른다. */
    public void refresh(Player player) {
        SkillData data = data(player);
        Set<String> usable = new LinkedHashSet<>();
        for (SkillDefinition skill : registry.all()) {
            ConditionSet condition = conditions.get(skill.id());
            if (condition == null || !skill.auto() && !data.levels.containsKey(skill.id())) continue;
            if (stats.getLevel(player) >= skill.level() && condition.isMet(player)) usable.add(skill.id());
        }
        Set<String> opened = new LinkedHashSet<>(data.refreshed ? usable : Set.of()); // 접속할 때 이미 쓸 수 있던 것은 새로 열린 것이 아니다
        opened.removeAll(data.usable);
        announce(player, opened);
        data.usable = usable;
        data.refreshed = true;

        if (availablePoints(player) < 0) takeBackPoints(player, data, opened);
        applyPassiveStats(player, data);
        updatePowers(player, data);
        onChange.accept(player);
    }

    /**
     * 레벨이 내려가거나, 전에 강화해 둔 스킬이 다시 열려 포인트가 모자라게 된 경우.
     * 지금 쓰던 스킬의 강화가 사라지지 않게 방금 열린 스킬부터 되돌린다.
     */
    private void takeBackPoints(Player player, SkillData data, Set<String> opened) {
        opened.forEach(id -> data.levels.replace(id, 1));
        boolean all = availablePoints(player) < 0;
        if (all) resetLevels(data);
        data.store();
        core.markChanged(player);
        player.sendMessage(all ? "§e[스킬] §f스킬 포인트가 모자라서 찍은 포인트를 모두 되돌렸습니다. §7/스킬"
                : "§e[스킬] §f스킬 포인트가 모자라서 방금 열린 스킬은 1레벨부터 시작합니다. §7/스킬");
    }

    private void announce(Player player, Set<String> opened) {
        List<String> names = opened.stream().map(registry::get).filter(SkillDefinition::auto).map(SkillDefinition::name).toList();
        if (names.isEmpty()) return;
        String text = names.size() > 6 ? String.join(", ", names.subList(0, 6)) + " 외 " + (names.size() - 6) + "개" : String.join(", ", names);
        player.sendMessage("§e[스킬] §f새 스킬을 배웠습니다: §a" + text + " §7/스킬");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1, 1.4f);
    }

    private void applyPassiveStats(Player player, SkillData data) {
        Set<String> active = new HashSet<>();
        for (SkillDefinition skill : usablePassives(player)) {
            int level = getSkillLevel(player, skill.id());
            List<StatModifier> modifiers = new ArrayList<>();
            for (PassiveEffect effect : skill.effects()) {
                if (effect.kind() != PassiveEffect.Kind.STAT) continue;
                modifiers.add(new StatModifier(effect.stat(), effect.type(), skill.value(effect.value(), level)));
            }
            if (modifiers.isEmpty()) continue;
            String source = "rpgskill:passive:" + skill.id();
            active.add(source);
            stats.setSource(player, source, modifiers); // 값이 그대로면 아무 일도 하지 않는다
        }
        for (String old : data.passiveSources) {
            if (!active.contains(old)) stats.removeSource(player, old);
        }
        data.passiveSources.clear();
        data.passiveSources.addAll(active);
    }

    public List<SkillDefinition> usablePassives(Player player) {
        SkillData data = players.get(player.getUniqueId());
        if (data == null) return List.of();
        List<SkillDefinition> result = new ArrayList<>();
        for (String id : data.usable) {
            SkillDefinition skill = registry.get(id);
            if (skill != null && skill.passive()) result.add(skill);
        }
        return result;
    }

    // ==========================================
    // 배우기
    // ==========================================

    @Override
    public Set<String> getSkillIds() {
        Set<String> ids = new LinkedHashSet<>();
        registry.all().forEach(skill -> ids.add(skill.id()));
        return ids;
    }

    @Override
    public boolean hasSkill(Player player, String skillId) {
        SkillData data = players.get(player.getUniqueId());
        return data != null && data.usable.contains(skillId) && registry.get(skillId) != null;
    }

    /** 직업이 달라 지금은 못 쓰더라도 배워 두었으면 true. */
    public boolean isLearned(Player player, String skillId) {
        return data(player).levels.containsKey(skillId) || hasSkill(player, skillId);
    }

    @Override
    public int getSkillLevel(Player player, String skillId) {
        if (!hasSkill(player, skillId)) return 0;
        return Math.min(registry.get(skillId).maxLevel(), data(player).levels.getOrDefault(skillId, 1));
    }

    @Override
    public boolean grantSkill(Player player, String skillId) {
        SkillDefinition skill = registry.get(skillId);
        if (skill == null || skill.auto() || isLearned(player, skillId)) return false;
        SkillData data = data(player);
        data.levels.put(skillId, 1);
        changed(player, data);
        // 스킬북은 바로 없어지므로 배운 기록도 바로 저장한다
        core.saveThen(player, () -> { }, () -> { });

        player.sendMessage("§e[스킬] §f새 스킬을 배웠습니다: §a" + skill.name() + " §7/스킬");
        if (skill.category() == SkillCategory.HIDDEN) {
            player.sendTitle("§d" + skill.name(), "§7잊힌 힘이 깨어났다", 10, 70, 20);
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
            Bukkit.broadcastMessage("§d누군가 잊힌 힘을 얻었다.");
        } else {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1, 1.4f);
        }
        Bukkit.getPluginManager().callEvent(new SkillLearnEvent(player, skillId));
        return true;
    }

    @Override
    public boolean revokeSkill(Player player, String skillId) {
        SkillData data = data(player);
        if (data.levels.remove(skillId) == null) return false;
        SkillDefinition skill = registry.get(skillId);
        if (skill == null || !skill.auto()) {
            for (int i = 0; i < SLOTS; i++) {
                if (skillId.equals(data.slots[i])) data.slots[i] = null;
            }
        }
        changed(player, data);
        return true;
    }

    /** 쓸 수 없는 이유. 없으면 비어 있다. */
    public List<String> unmet(Player player, SkillDefinition skill) {
        ConditionSet condition = conditions.get(skill.id());
        if (condition == null) return List.of("아직 쓸 수 없는 스킬입니다");
        List<String> reasons = new ArrayList<>();
        int level = stats.getLevel(player);
        if (level < skill.level()) reasons.add("레벨 " + skill.level() + " 이상 (지금 " + level + ")");
        reasons.addAll(condition.unmet(player));
        return reasons;
    }

    /** 쓸 수 있는 스킬. 배우는 레벨이 낮은 것부터. */
    public List<SkillDefinition> known(Player player, SkillCategory category) {
        return inOrder(category, skill -> hasSkill(player, skill.id())).toList();
    }

    /** 다음에 배울 스킬 몇 개. 다른 직업의 스킬은 빼고, 히든 스킬은 있다는 것도 알려 주지 않는다. */
    public List<SkillDefinition> upcoming(Player player, SkillCategory category) {
        if (category == SkillCategory.HIDDEN) return List.of();
        return inOrder(category, skill -> !hasSkill(player, skill.id()) && (category == SkillCategory.COMMON || isWithinReach(player, skill)))
                .limit(settings.previewCount).toList();
    }

    private Stream<SkillDefinition> inOrder(SkillCategory category, Predicate<SkillDefinition> filter) {
        return registry.all().stream().filter(skill -> skill.category() == category).filter(filter).sorted(Comparator.comparingInt(SkillDefinition::level));
    }

    /** 첫 번째 조건만 맞으면 true. 직업 스킬은 첫 조건이 직업이라서, 내 직업의 다음 단계 스킬을 고를 때 쓴다. */
    private boolean isWithinReach(Player player, SkillDefinition skill) {
        ConditionSet condition = conditions.get(skill.id());
        return condition != null && !condition.conditions().isEmpty() && condition.conditions().getFirst().test(player);
    }

    // ==========================================
    // 포인트
    // ==========================================

    public int totalPoints(Player player) {
        return (stats.getLevel(player) - 1) * settings.pointsPerLevel;
    }

    /** 지금 쓸 수 있는 스킬에 찍은 것만 센다. 직업을 바꾸면 전 직업에 찍은 포인트는 저절로 돌아온다. */
    public int availablePoints(Player player) {
        int spent = 0;
        for (String id : data(player).usable) spent += Math.max(0, getSkillLevel(player, id) - 1);
        return totalPoints(player) - spent;
    }

    /** 안내 문구를 돌려준다. 강화했으면 null. */
    public String upgrade(Player player, SkillDefinition skill) {
        int level = getSkillLevel(player, skill.id());
        if (level == 0) return "아직 배우지 않은 스킬입니다.";
        if (level >= skill.maxLevel()) return "이미 최고 레벨입니다.";
        if (availablePoints(player) < 1) return "스킬 포인트가 부족합니다.";
        setLevel(player, skill, level + 1);
        return null;
    }

    /** 안내 문구를 돌려준다. 되돌렸으면 null. */
    public String downgrade(Player player, SkillDefinition skill) {
        String problem = respecProblem(player);
        if (problem != null) return problem;
        int level = getSkillLevel(player, skill.id());
        if (level <= 1) return "되돌릴 포인트가 없습니다.";
        setLevel(player, skill, level - 1);
        return null;
    }

    /** 포인트를 되돌릴 수 없는 곳이면 이유, 아니면 null. */
    public String respecProblem(Player player) {
        if (core.isInCombat(player)) return "전투 중에는 되돌릴 수 없습니다.";
        return settings.isRespecArea(player.getLocation()) ? null : "마을에서만 되돌릴 수 있습니다.";
    }

    public void setLevel(Player player, SkillDefinition skill, int level) {
        SkillData data = data(player);
        data.levels.put(skill.id(), Math.clamp(level, 1, skill.maxLevel()));
        changed(player, data);
    }

    /** 배운 스킬은 그대로 두고 찍은 포인트만 모두 되돌린다. */
    public void resetPoints(Player player) {
        SkillData data = data(player);
        resetLevels(data);
        changed(player, data);
    }

    private static void resetLevels(SkillData data) {
        data.levels.replaceAll((id, level) -> 1);
    }

    // ==========================================
    // 장착
    // ==========================================

    /** 장착한 스킬. 비었거나 지금 쓸 수 없는 스킬이면 null. */
    public SkillDefinition equipped(Player player, int slot) {
        String id = data(player).slots[slot];
        return id != null && hasSkill(player, id) ? registry.get(id) : null;
    }

    /** 이 스킬을 칸에 등록할 수 없는 이유. 없으면 null. */
    public String equipProblem(Player player, SkillDefinition skill) {
        if (!hasSkill(player, skill.id())) return "아직 배우지 않은 스킬입니다.";
        if (skill.passive()) return "패시브는 등록하지 않아도 늘 적용됩니다.";
        return lockProblem(player);
    }

    private String lockProblem(Player player) {
        return settings.combatLock && core.isInCombat(player) ? "전투 중에는 스킬을 바꿀 수 없습니다." : null;
    }

    /** 안내 문구를 돌려준다. 등록했으면 null. skill이 null이면 뺀다. */
    public String equip(Player player, int slot, SkillDefinition skill) {
        String problem = skill == null ? lockProblem(player) : equipProblem(player, skill);
        if (problem != null) return problem;
        SkillData data = data(player);
        if (skill != null) {
            for (int i = 0; i < SLOTS; i++) {
                if (skill.id().equals(data.slots[i])) data.slots[i] = data.slots[slot]; // 이미 장착했으면 자리를 맞바꾼다
            }
        }
        data.slots[slot] = skill == null ? null : skill.id();
        changed(player, data);
        return null;
    }

    // ==========================================
    // 피해 미리 보기
    // ==========================================

    /** 지금 스탯으로 계산한 피해. 피해를 주지 않는 스킬이면 null. */
    public DamageEstimate damageOf(Player player, SkillDefinition skill, int level) {
        double coefficient = skill.damagePercent(level) / 100;
        if (coefficient <= 0) return null;
        SkillData data = data(player);
        updatePowers(player, data);
        SkillData.Power power = data.powers.get(skill.kind());
        return new DamageEstimate(Math.round(power.normal() * coefficient), Math.round(power.critical() * coefficient));
    }

    /** 스킬은 늘 1번의 무기로 쓴다. 물약을 들면 무기의 공격력이 빠지므로 무기를 들었을 때의 값을 그대로 둔다. */
    private void updatePowers(Player player, SkillData data) {
        if (player.getInventory().getHeldItemSlot() != WEAPON_SLOT && !data.powers.isEmpty()) return;
        double bonus = 0;
        for (SkillDefinition passive : usablePassives(player)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.when() == PassiveEffect.When.ALWAYS) bonus += passive.value(effect.value(), getSkillLevel(player, passive.id()));
            }
        }
        for (DamageKind kind : new DamageKind[]{DamageKind.PHYSICAL, DamageKind.MAGIC, null}) {
            DamageRequest request = DamageRequest.skill(kind, 1);
            data.powers.put(kind, new SkillData.Power(stats.estimateDamage(player, request, false) * (1 + bonus / 100),
                    stats.estimateDamage(player, request, true) * (1 + bonus / 100)));
        }
    }

    // ==========================================
    // 재사용 대기
    // ==========================================

    @Override
    public double getCooldown(Player player, String skillId) {
        Long end = data(player).cooldowns.get(skillId);
        return end == null ? 0 : Math.max(0, (end - System.currentTimeMillis()) / 1000.0);
    }

    /** 재사용 대기시간 감소까지 적용한 시간(초). */
    public double cooldownOf(Player player, SkillDefinition skill, int level) {
        return Math.max(0, skill.cooldown().at(level) * (1 - stats.getStats(player).get(DetailStat.COOLDOWN_REDUCTION) / 100));
    }

    public void startCooldown(Player player, String key, double seconds) {
        data(player).cooldowns.put(key, System.currentTimeMillis() + Math.round(seconds * 1000));
    }

    @Override
    public void reduceCooldown(Player player, String skillId, double seconds) {
        Long end = data(player).cooldowns.get(skillId);
        if (end == null || end <= System.currentTimeMillis()) return;
        data(player).cooldowns.put(skillId, end - Math.round(seconds * 1000));
        onChange.accept(player);
    }

    public void clearCooldowns(Player player) {
        data(player).cooldowns.clear();
        onChange.accept(player);
    }

    /** 장착한 다른 스킬의 재사용 대기를 줄인다. */
    public void reduceOthers(Player player, String except, double seconds) {
        for (String id : data(player).slots) {
            if (id != null && !id.equals(except)) reduceCooldown(player, id, seconds);
        }
    }

    // ==========================================
    // 시전
    // ==========================================

    @Override
    public void setWeaponCheck(BiPredicate<Player, ItemStack> check) {
        weaponCheck = check;
    }

    @Override
    public void setAllyCheck(BiPredicate<Player, Player> check) {
        targets.setAllyCheck(check);
    }

    /** 스킬 칸의 조작을 했을 때. 안내 문구를 돌려준다. 시전했거나 빈칸이면 null. */
    public String pressSlot(Player player, int slot) {
        SkillDefinition skill = equipped(player, slot);
        if (skill == null) return null;
        ItemStack weapon = player.getInventory().getItem(WEAPON_SLOT);
        if (!isWeapon(player, weapon)) return weaponCheck == null ? "1번 칸에 무기가 필요합니다" : "1번 칸에 직업 무기가 필요합니다. 없으면 관리자에게 말해 주세요";
        if (!items.isUsable(player, weapon)) return "이 무기를 쓰기에는 레벨이 모자랍니다";
        double left = getCooldown(player, skill.id());
        if (left > 0) return skill.name() + " 재사용 대기 " + SkillDefinition.format(Math.max(0.1, left)) + "초";
        ConditionSet condition = castConditions.get(skill.id());
        if (!condition.isMet(player)) return condition.unmet(player).getFirst();
        return cast(player, skill, getSkillLevel(player, skill.id()), false);
    }

    public Settings settings() {
        return settings;
    }

    /** 손에 든 것이 스킬을 쓰는 무기이거나, 직업에 맞지 않더라도 무기인지. */
    public boolean holdsWeapon(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        return isWeapon(player, item) || items.isWeapon(item) || settings.isWeapon(item);
    }

    /** 이 무기로 스킬이 나가는지. */
    public boolean isClassWeapon(Player player, ItemStack item) {
        return isWeapon(player, item);
    }

    /** 무기 종류. RPG 무기가 아니면 바탕 아이템으로 정한다. 무기가 아니면 null. */
    public String weaponType(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        String type = items.weaponType(item);
        if (type != null) return type;
        String name = item.getType().name();
        if (name.equals("BOW") || name.equals("CROSSBOW")) return "bow";
        if (name.equals("MACE")) return "mace";
        if (name.equals("SHIELD")) return "shield";
        if (name.endsWith("_SWORD")) return "sword";
        if (name.endsWith("_AXE")) return "axe";
        return name.endsWith("_SPEAR") || name.equals("TRIDENT") ? "spear" : null;
    }

    /** 1번의 무기가 방패처럼 우클릭으로 막는 무기인지. 그러면 우클릭으로는 스킬이 나가지 않는다. */
    public boolean blocksWithWeapon(Player player) {
        String type = weaponType(player.getInventory().getItem(WEAPON_SLOT));
        return type != null && settings.blockWeapons.contains(type);
    }

    public Map<String, String> weaponTypes() {
        return items.weaponTypes();
    }

    /** 무기에 적힌 기본 공격의 종류. 적혀 있지 않으면 마법. */
    public DamageKind damageKind(ItemStack weapon) {
        String id = weapon.hasItemMeta() ? weapon.getItemMeta().getPersistentDataContainer().get(RpgStatApi.DAMAGE_KIND_KEY, PersistentDataType.STRING) : null;
        DamageKind kind = id == null ? null : DamageKind.find(id);
        return kind == null ? DamageKind.MAGIC : kind;
    }

    public void dropAbility(Player player) {
        items.dropKey(player, targets.aimedEnemy(player, ABILITY_RANGE));
    }

    private boolean isWeapon(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        return weaponCheck != null ? weaponCheck.test(player, item) : items.isWeapon(item) || settings.isWeapon(item);
    }

    /** 안내 문구를 돌려준다. 시전했으면 null. */
    private String cast(Player player, SkillDefinition skill, int level, boolean free) {
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR || !canCast(player, skill)) return "지금은 스킬을 쓸 수 없습니다";
        LivingEntity target = null;
        if (skill.target() != null) {
            target = skill.target().ally() ? targets.aimedAlly(player, skill.target().range())
                    : targets.aimedEnemy(player, skill.target().range());
            if (target == null || target.equals(player) && !skill.target().self()) return "대상이 없습니다";
        }
        SkillCastEvent event = new SkillCastEvent(player, skill.id(), level, free);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return "지금은 스킬을 쓸 수 없습니다";

        SkillData data = data(player);
        // 효과가 재사용 대기를 줄일 수 있으므로 먼저 시작하고, 시전하지 못하면 되돌린다
        Long previous = data.cooldowns.get(skill.id());
        double cooldown = cooldownOf(player, skill, level);
        if (!free) startCooldown(player, skill.id(), cooldown);
        SkillCast cast = new SkillCast(player, skill, level, target, false, free, () -> data.life);
        if (!engine.run(cast, skill.mythic()) || cast.failed()) {
            if (previous == null) data.cooldowns.remove(skill.id());
            else data.cooldowns.put(skill.id(), previous);
            return cast.failed() ? "쓸 수 있는 대상이나 자리가 없습니다" : "스킬 효과를 불러오지 못했습니다. 관리자에게 알려 주세요";
        }
        player.swingMainHand();
        if (!free) {
            rollReset(player, skill);
            applyItemEffects(cast);
        }
        onChange.accept(player);
        return null;
    }

    /** 장비의 고유 효과에 스킬을 썼다고 알린다. "다음 스킬이 한 번 더" 나가는 효과가 있었으면 한 번 더 시전한다. */
    private void applyItemEffects(SkillCast cast) {
        Player player = cast.caster();
        // 이번 시전으로 생기는 표시는 다음 스킬에 써야 하므로 먼저 확인한다
        boolean echo = items.useEcho(player, cast.skill());
        items.skillCast(player, cast.target());
        if (!echo) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (cast.active()) cast(player, cast.skill(), cast.level(), true);
        }, ECHO_DELAY);
    }

    private boolean canCast(Player player, SkillDefinition skill) {
        if (stats.canUseSkill(player, skill.id())) return true;
        if (!skill.ignoreSilence()) return false;
        for (BuffView buff : stats.getBuffs(player)) {
            // 보스전에서 막은 스킬은 침묵과 상관없이 쓸 수 없다. 무엇을 막는지는 알 수 없어 넓게 막는다
            if (buff.id().equals(STUN) || buff.persistent()) return false;
        }
        return true;
    }

    private void rollReset(Player player, SkillDefinition cast) {
        for (SkillDefinition passive : usablePassives(player)) {
            for (PassiveEffect effect : passive.effects()) {
                if (effect.kind() != PassiveEffect.Kind.RESET || cast.cooldown().at(1) > effect.limit()) continue;
                double chance = passive.value(effect.value(), getSkillLevel(player, passive.id()));
                if (ThreadLocalRandom.current().nextDouble(100) < chance) data(player).cooldowns.remove(cast.id());
            }
        }
    }

    @Override
    public boolean castFree(Player player, String skillId) {
        int level = getSkillLevel(player, skillId);
        return level > 0 && !registry.get(skillId).passive() && cast(player, registry.get(skillId), level, true) == null;
    }

    /** 배우지 않은 스킬도 시전한다. 관리자가 효과를 확인할 때 쓴다. */
    public String castTest(Player player, SkillDefinition skill, int level) {
        if (skill.passive()) return "패시브는 시전할 수 없습니다";
        return cast(player, skill, Math.clamp(level, 1, skill.maxLevel()), true);
    }

    /** 패시브가 발동하는 MythicMobs 스킬. */
    public void trigger(Player player, SkillDefinition passive, LivingEntity target) {
        SkillData data = data(player);
        engine.run(new SkillCast(player, passive, getSkillLevel(player, passive.id()), target, true, true, () -> data.life), passive.mythic());
    }

    public List<String> describeSlots(Player player) {
        return Arrays.stream(data(player).slots).map(id -> id == null ? "-" : id).toList();
    }
}
