package org.rpg.rpgClass.core;

import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgClass.api.RpgClassApi;
import org.rpg.rpgClass.item.Ticket;
import org.rpg.rpgClass.item.Tickets;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.StatAdvisor;
import org.rpg.rpgStat.api.StatModifier;
import org.rpg.rpgStat.api.StatSnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/** 직업 선택, 전직, 직업 보너스를 관리한다. {@link #shown}을 빼고는 메인 스레드에서만 쓴다. */
public final class ClassService implements RpgClassApi {

    private static final String MODULE = "rpgclass";
    private static final String BONUS_SOURCE = "rpgclass:bonus";

    /** 전직 조건 하나와 채웠는지. */
    public record Check(String text, boolean met) {
    }

    /** 화면에 보여 줄 직업. 탭 플러그인은 다른 스레드에서 읽으므로 바뀔 때마다 새로 만든다. */
    public record Shown(String name, String title, int stage) {
    }

    /** @param text 화면에 보일 문구. null이면 조건이 스스로 설명한다 */
    private record Requirement(Condition condition, String text) {
    }

    private static final class State {
        /** 고르지 않았으면 null. 설정에서 지운 직업이 남아 있을 수 있다. */
        private String classId;
        private int stage;
        /** 전직할 수 있다고 알린 단계. */
        private int announced;
    }

    private final RpgCoreApi core;
    private final RpgStatApi stats;
    private final Tickets tickets;
    private final Weapons weapons;
    private final Logger logger;
    private final Map<UUID, State> players = new HashMap<>();
    private final Map<UUID, Shown> shown = new ConcurrentHashMap<>();
    /** 직업마다 단계별 조건. 읽지 못한 단계는 들어 있지 않아 전직할 수 없다. */
    private final Map<String, Map<Integer, List<Requirement>>> requirements = new HashMap<>();
    /** 처음 골랐을 때 한 번만 주는 보상. 무기는 {@link #starters}에 따로 둔다. */
    private final Map<String, RewardSet> firstRewards = new HashMap<>();
    /** 직업마다 처음 주는 RpgItem 무기의 이름. 잃어버리면 얻기권으로 다시 받고, 직업을 바꾸면 사라진다. */
    private final Map<String, List<String>> starters = new HashMap<>();
    private ClassConfig config;

    public ClassService(RpgCoreApi core, RpgStatApi stats, Tickets tickets, Weapons weapons, ClassConfig config, Logger logger) {
        this.core = core;
        this.stats = stats;
        this.tickets = tickets;
        this.weapons = weapons;
        this.config = config;
        this.logger = logger;
    }

    public ClassConfig config() {
        return config;
    }

    public RpgCoreApi core() {
        return core;
    }

    // ==========================================
    // 설정
    // ==========================================

    /**
     * 조건과 보상까지 읽고 검사한다. 다른 모듈이 조건을 모두 등록한 뒤에 부른다.
     *
     * @param problems 잘못 적힌 조건과 보상의 설명을 받는다. 그 전직은 잠기고 그 보상은 주지 않는다
     * @return 실행하면 설정을 바꾸고 접속한 유저에게 적용한다
     */
    public Runnable prepare(ClassConfig next, Consumer<String> problems) {
        Map<String, Map<Integer, List<Requirement>>> nextRequirements = new HashMap<>();
        Map<String, RewardSet> nextRewards = new HashMap<>();
        Map<String, List<String>> nextStarters = new HashMap<>();
        ClassConfig current = config;
        config = next; // 새로 넣은 직업을 조건에서 바로 쓸 수 있게 읽는 동안만 바꾼다
        try {
            read(next, nextRequirements, nextRewards, nextStarters, problems);
        } finally {
            config = current;
        }
        return () -> {
            config = next;
            requirements.clear();
            requirements.putAll(nextRequirements);
            firstRewards.clear();
            firstRewards.putAll(nextRewards);
            starters.clear();
            starters.putAll(nextStarters);
            for (Player player : Bukkit.getOnlinePlayers()) {
                State state = players.get(player.getUniqueId());
                if (state != null) apply(player, state);
            }
        };
    }

    private void read(ClassConfig next, Map<String, Map<Integer, List<Requirement>>> requirements,
                      Map<String, RewardSet> firstRewards, Map<String, List<String>> starters, Consumer<String> problems) {
        for (ClassDefinition definition : next.classes()) {
            Map<Integer, List<Requirement>> byStage = new HashMap<>();
            for (StageRule rule : next.stages()) {
                try {
                    byStage.put(rule.stage(), parse(definition, rule));
                } catch (IllegalArgumentException e) {
                    problems.accept(definition.name() + "의 " + rule.stage() + "차 전직 조건을 읽지 못해 잠갔습니다: " + e.getMessage());
                }
            }
            requirements.put(definition.id(), byStage);
            if (definition.firstRewards().isEmpty()) continue;
            try {
                core.parseRewards(definition.firstRewards()); // 몇 번째 줄이 틀렸는지 맞게 나오도록 나누기 전에 확인한다
                List<Map<?, ?>> weaponRewards = definition.firstRewards().stream().filter(this::isWeapon).toList();
                List<Map<?, ?>> others = definition.firstRewards().stream().filter(raw -> !weaponRewards.contains(raw)).toList();
                starters.put(definition.id(), weaponRewards.stream().map(raw -> raw.get("item").toString()).distinct().toList());
                if (!others.isEmpty()) firstRewards.put(definition.id(), core.parseRewards(others));
            } catch (IllegalArgumentException e) {
                problems.accept(definition.name() + "의 first-rewards를 읽지 못해 주지 않습니다: " + e.getMessage());
            }
        }
    }

    /** @param raw 이미 올바른 것을 확인한 보상 한 줄 */
    private boolean isWeapon(Map<?, ?> raw) {
        return "item".equals(raw.get("type")) && weapons.type(core.createItems(raw.get("item").toString(), 1).getFirst()) != null;
    }

    private List<Requirement> parse(ClassDefinition definition, StageRule rule) {
        if (rule.conditions().isEmpty()) return List.of();
        List<String> texts = new ArrayList<>();
        List<Map<Object, Object>> raws = new ArrayList<>();
        for (Map<?, ?> raw : rule.conditions()) {
            Map<Object, Object> filled = new HashMap<>();
            raw.forEach((key, value) -> filled.put(key, value instanceof String text ? text.replace("{class}", definition.id()) : value));
            Object text = filled.remove("text"); // RpgCore는 모르는 항목이 있으면 거절한다
            texts.add(text == null ? null : text.toString());
            raws.add(filled);
        }
        List<Condition> conditions = core.parseConditions(raws).conditions();
        List<Requirement> result = new ArrayList<>();
        for (int i = 0; i < conditions.size(); i++) result.add(new Requirement(conditions.get(i), texts.get(i)));
        return result;
    }

    // ==========================================
    // 접속과 종료
    // ==========================================

    public boolean isLoaded(Player player) {
        return players.containsKey(player.getUniqueId());
    }

    public void join(Player player) {
        ConfigurationSection saved = core.getData(player, MODULE);
        State state = new State();
        state.classId = saved.getString("class");
        state.stage = state.classId == null ? 0 : Math.max(1, saved.getInt("stage"));
        players.put(player.getUniqueId(), state);
        // 전직은 저장됐는데 레벨이 저장되기 전에 서버가 꺼진 경우
        StageRule rule = config.stage(getStage(player));
        if (rule != null && rule.ascend() && stats.getLevel(player) == rule.level()) stats.ascend(player);
        apply(player, state);
    }

    public void quit(Player player) {
        if (players.remove(player.getUniqueId()) == null) return;
        shown.remove(player.getUniqueId());
        stats.removeSource(player, BONUS_SOURCE);
    }

    private State state(Player player) {
        State state = players.get(player.getUniqueId());
        if (state == null) throw new IllegalStateException("직업을 아직 불러오지 않은 유저입니다: " + player.getName());
        return state;
    }

    /** 바뀐 직업을 저장하고 적용한다. */
    private void change(Player player, String classId, int stage) {
        State state = state(player);
        state.classId = classId;
        state.stage = stage;
        state.announced = 0;
        ConfigurationSection saved = core.getData(player, MODULE);
        saved.set("class", classId);
        saved.set("stage", classId == null ? null : stage);
        core.saveThen(player, () -> { }, () -> logger.warning("직업을 저장하지 못했습니다. 5초 뒤에 다시 저장합니다: " + player.getUniqueId()));
        apply(player, state);
    }

    private void apply(Player player, State state) {
        ClassDefinition definition = definition(player);
        if (definition == null) shown.remove(player.getUniqueId());
        else shown.put(player.getUniqueId(), new Shown(definition.name(), getTitle(player), getStage(player)));
        updateBonus(player, stats.getStats(player));
    }

    // ==========================================
    // 조회
    // ==========================================

    /** 고르지 않았거나 설정에 없는 직업이면 null. */
    public ClassDefinition definition(Player player) {
        State state = players.get(player.getUniqueId());
        return state == null || state.classId == null ? null : config.get(state.classId);
    }

    @Override
    public String getClassId(Player player) {
        ClassDefinition definition = definition(player);
        return definition == null ? null : definition.id();
    }

    @Override
    public String getTitle(Player player) {
        ClassDefinition definition = definition(player);
        return definition == null ? null : definition.title(getStage(player));
    }

    @Override
    public int getStage(Player player) {
        // 설정에서 단계를 줄였을 수 있다
        return definition(player) == null ? 0 : Math.min(state(player).stage, config.maxStage());
    }

    /** 다른 스레드에서도 부를 수 있다. 직업이 없으면 null. */
    public Shown shown(UUID player) {
        return shown.get(player);
    }

    /** 1번 칸의 아이템으로 스킬을 쓸 수 있는지. 직업이 없으면 어느 직업의 무기든 된다. */
    public boolean isClassWeapon(Player player, ItemStack item) {
        String type = weapons.type(item);
        ClassDefinition own = definition(player);
        if (own != null) return own.canUse(type, item);
        return config.classes().stream().anyMatch(definition -> definition.canUse(type, item));
    }

    // ==========================================
    // 직업 보너스
    // ==========================================

    /** 스탯이 바뀔 때마다 부른다. 보너스는 세부 스탯만 올리므로 특화 스탯이 다시 바뀌지 않아 되풀이되지 않는다. */
    public void updateBonus(Player player, StatSnapshot current) {
        if (!isLoaded(player)) return;
        ClassDefinition definition = definition(player);
        stats.setSource(player, BONUS_SOURCE, definition == null ? List.of() : bonus(definition, current));
    }

    public List<StatModifier> bonus(ClassDefinition definition, StatSnapshot current) {
        double points = Math.max(0, current.get(definition.stat())); // 디버프로 음수가 될 수 있다
        if (points == 0) return List.of();
        return definition.bonus().entrySet().stream().map(entry -> StatModifier.flat(entry.getKey(), entry.getValue() * points)).toList();
    }

    public Map<DetailStat, Double> perPoint(GeneralStat stat) {
        return stats.getPerPoint(stat);
    }

    /** 스탯 창에 보여 줄 추천과 직업 보너스. */
    public StatAdvisor advisor() {
        return new StatAdvisor() {
            @Override
            public List<GeneralStat> recommended(Player player) {
                ClassDefinition definition = definition(player);
                return definition == null ? List.of() : definition.recommended();
            }

            @Override
            public Map<DetailStat, Double> bonus(Player player, GeneralStat stat) {
                ClassDefinition definition = definition(player);
                return definition == null || definition.stat() != stat ? Map.of() : definition.bonus();
            }
        };
    }

    public StatSnapshot statsOf(Player player) {
        return stats.getStats(player);
    }

    // ==========================================
    // 직업 고르기
    // ==========================================

    private boolean needsTicket(Player player) {
        return definition(player) != null && (getStage(player) > 1 || stats.getLevel(player) > config.freeChangeMaxLevel);
    }

    /** 이 직업으로 바꿀 수 없는 이유. 바꿀 수 있으면 null. */
    public String chooseProblem(Player player, ClassDefinition target) {
        ClassDefinition current = definition(player);
        if (target.equals(current)) return "이미 " + target.name() + "입니다.";
        if (player.isDead()) return "지금은 직업을 바꿀 수 없습니다.";
        if (core.isInCombat(player)) return "전투 중에는 직업을 바꿀 수 없습니다.";
        if (!stats.canTravel(player)) return "보스전에서는 직업을 바꿀 수 없습니다.";
        if (current != null) {
            if (!config.isTown(player.getLocation())) return "직업은 마을에서만 바꿀 수 있습니다.";
            if (needsTicket(player) && !tickets.has(player, Ticket.CHANGE)) return "직업 변경권이 필요합니다.";
        }
        return roomProblem(player, target, missingWeapons(player, target).size());
    }

    /** 고르기 전에 보여 줄 안내. */
    public List<String> chooseDetails(Player player) {
        List<String> lines = new ArrayList<>();
        if (definition(player) == null) {
            lines.add("§7" + config.freeChangeMaxLevel + "레벨까지는 마을에서");
            lines.add("§7자유롭게 바꿀 수 있습니다.");
            return lines;
        }
        lines.add("§7직업 스킬만 바뀝니다.");
        lines.add("§7전직 단계와 찍은 스탯은 그대로입니다.");
        lines.add("§c지금 직업의 거래 불가 무기는 사라지고,");
        lines.add("§c거기에 박은 룬과 인챈트도 돌아오지 않습니다.");
        if (needsTicket(player)) lines.add("§e직업 변경권 1장을 씁니다.");
        return lines;
    }

    /** 안내 문구를 돌려준다. 바꿨으면 null. */
    public String choose(Player player, String classId) {
        ClassDefinition target = config.get(classId);
        if (target == null) return "없는 직업입니다."; // 창을 띄워 둔 사이에 설정을 다시 읽었다
        String problem = chooseProblem(player, target);
        if (problem != null) return problem;
        if (needsTicket(player) && !tickets.consume(player, Ticket.CHANGE)) return "직업 변경권이 필요합니다.";

        change(player, target.id(), Math.max(1, state(player).stage));
        String title = getTitle(player);
        player.sendMessage("§a[직업] §f" + withSubject(title) + " 되었습니다.");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1, 1);
        removeOldWeapons(player, target);
        List<ItemStack> missing = missingWeapons(player, target);
        if (!missing.isEmpty()) giveWeapons(player, missing);
        RewardSet rewards = firstRewards.get(target.id());
        String source = "class:first:" + target.id();
        if (rewards != null && !core.hasClaimed(player, source)) core.claimOnce(player, source, target.name() + " 선택", rewards);
        return null;
    }

    /** 관리자가 조건 없이 바꾼다. target이 null이면 단계까지 지운다. 전 직업의 무기는 사라지고 새 무기는 주지 않는다. */
    public void force(Player player, ClassDefinition target) {
        change(player, target == null ? null : target.id(), target == null ? 0 : Math.max(1, state(player).stage));
        removeOldWeapons(player, target);
    }

    // ==========================================
    // 직업 무기
    // ==========================================

    /** 직업무기 얻기권 한 장으로 지금 직업의 첫 무기 중 없는 것을 준다. 안내 문구를 돌려준다. 주었으면 null. 주지 못하면 얻기권은 남는다. */
    public String useWeaponTicket(Player player) {
        ClassDefinition own = definition(player);
        if (own == null) return isLoaded(player) ? "먼저 직업을 골라 주세요. §f/직업" : "아직 불러오는 중입니다. 잠시 후 다시 해 주세요.";
        if (player.isDead()) return "지금은 받을 수 없습니다.";
        if (starters.getOrDefault(own.id(), List.of()).isEmpty()) return "받을 수 있는 직업 무기가 없습니다. 관리자에게 알려 주세요.";
        List<ItemStack> missing = missingWeapons(player, own);
        if (missing.isEmpty()) return "이미 직업 무기가 있습니다. 인벤토리와 엔더 상자를 확인해 주세요.";
        String problem = roomProblem(player, own, missing.size());
        if (problem != null) return problem;
        if (!tickets.consume(player, Ticket.WEAPON)) return "직업무기 얻기권이 필요합니다.";
        giveWeapons(player, missing);
        return null;
    }

    /** 보관함에 쌓이지 않게 자리가 있을 때만 준다. 이 직업이 되면 사라질 무기의 칸도 빈칸으로 센다. */
    private String roomProblem(Player player, ClassDefinition target, int amount) {
        long empty = Arrays.stream(player.getInventory().getStorageContents())
                .filter(item -> item == null || item.getType().isAir() || isOldWeapon(item, target)).count();
        return empty < amount ? "직업 무기를 받으려면 인벤토리에 빈칸이 " + amount + "칸 필요합니다." : null;
    }

    private void giveWeapons(Player player, List<ItemStack> given) {
        String names = given.stream().map(item -> item.getItemMeta().getDisplayName()).collect(Collectors.joining("§f, "));
        core.giveItems(player, given, "직업 무기");
        player.sendMessage("§a[직업] §f직업 무기를 받았습니다: " + names);
        player.sendMessage("§7무기를 1번 칸에 두면 스킬을 쓸 수 있습니다. 팔거나 버릴 수 없고, 직업을 바꾸면 사라집니다.");
    }

    /**
     * 직업을 고르거나 얻기권으로 받은 무기 중 이 직업의 것이 아닌지. 직접 구한 무기는 묶여 있지 않아 언제나 false다.
     *
     * @param target 직업이 없으면 null
     */
    private boolean isOldWeapon(ItemStack item, ClassDefinition target) {
        String id = item == null || item.getType().isAir() ? null : weapons.boundId(item);
        return id != null && (target == null || !starters.getOrDefault(target.id(), List.of()).contains(id));
    }

    /** 직업이 바뀐 뒤 전 직업의 무기를 없앤다. 묶인 무기는 유저의 인벤토리, 엔더 상자, 커서, 2x2 조합 칸에만 있을 수 있다. */
    private void removeOldWeapons(Player player, ClassDefinition target) {
        List<String> removed = new ArrayList<>();
        List<Inventory> places = new ArrayList<>(List.of(player.getInventory(), player.getEnderChest()));
        Inventory open = player.getOpenInventory().getTopInventory();
        if (open.getType() == InventoryType.CRAFTING) places.add(open);
        for (Inventory place : places) {
            ItemStack[] contents = place.getContents();
            for (int slot = 0; slot < contents.length; slot++) {
                if (!isOldWeapon(contents[slot], target)) continue;
                removed.add(contents[slot].getItemMeta().getDisplayName());
                place.setItem(slot, null);
            }
        }
        ItemStack cursor = player.getItemOnCursor();
        if (isOldWeapon(cursor, target)) {
            removed.add(cursor.getItemMeta().getDisplayName());
            player.setItemOnCursor(null);
        }
        if (!removed.isEmpty()) player.sendMessage("§e[직업] §f전 직업의 무기가 사라졌습니다: " + String.join("§f, ", removed));
    }

    /**
     * 첫 무기 중 대신 쓸 것이 없는 것. 수호자의 창과 방패처럼 첫 무기가 여러 종류면 종류마다 따로 본다.
     * 첫 무기가 아닌 종류의 직업 무기가 있으면 그것을 대신 쓸 수 있다.
     */
    private List<ItemStack> missingWeapons(Player player, ClassDefinition own) {
        Set<String> owned = new HashSet<>();
        for (Inventory inventory : List.of(player.getInventory(), player.getEnderChest())) {
            for (ItemStack item : inventory.getContents()) {
                String type = item == null || isOldWeapon(item, own) ? null : weapons.type(item);
                if (type != null && weapons.canFight(player, item)) owned.add(type);
            }
        }
        List<ItemStack> first = new ArrayList<>();
        for (String id : starters.getOrDefault(own.id(), List.of())) {
            try {
                first.add(core.createItems(id, 1).getFirst());
            } catch (IllegalArgumentException e) {
                logger.warning(own.name() + "의 첫 무기를 만들지 못했습니다: " + e.getMessage()); // 그사이 지운 장비
            }
        }
        Set<String> others = new HashSet<>(own.weaponTypes());
        first.forEach(item -> others.remove(weapons.type(item)));
        boolean replaced = !Collections.disjoint(owned, others);
        List<ItemStack> missing = new ArrayList<>();
        for (ItemStack item : first) {
            String type = weapons.type(item);
            if (type == null || owned.contains(type) || own.weaponTypes().contains(type) && replaced) continue;
            weapons.bind(item);
            missing.add(item);
        }
        return missing;
    }

    // ==========================================
    // 전직
    // ==========================================

    /** 다음 전직. 직업이 없거나 마지막 단계면 null. */
    public StageRule nextStage(Player player) {
        return definition(player) == null ? null : config.stage(getStage(player) + 1);
    }

    /** 그 단계의 조건을 하나씩 확인한다. 조건을 읽지 못한 단계면 채울 수 없는 조건 하나를 돌려준다. */
    public List<Check> checks(Player player, StageRule rule) {
        List<Check> result = new ArrayList<>();
        result.add(new Check(rule.level() + "레벨", stats.getLevel(player) >= rule.level()));
        List<Requirement> parsed = requirements.getOrDefault(getClassId(player), Map.of()).get(rule.stage());
        if (parsed == null) result.add(new Check("아직 열리지 않은 전직", false));
        else parsed.forEach(requirement -> result.add(new Check(
                requirement.text() != null ? requirement.text() : requirement.condition().describe(player), requirement.condition().test(player))));
        return result;
    }

    public boolean canAdvance(Player player) {
        StageRule rule = nextStage(player);
        return rule != null && checks(player, rule).stream().allMatch(Check::met);
    }

    /**
     * 다음 단계로 전직한다. 안내 문구를 돌려준다. 전직했으면 null.
     *
     * @param stage 유저가 확인한 단계. 그사이 단계가 바뀌었으면 전직하지 않는다
     */
    public String advance(Player player, int stage) {
        StageRule rule = nextStage(player);
        if (rule == null || rule.stage() != stage || !canAdvance(player)) return "전직 조건이 부족합니다.";
        String problem = setStage(player, stage);
        if (problem != null) return problem;
        celebrate(player, rule);
        return null;
    }

    /** 조건 없이 단계를 정한다. 안내 문구를 돌려준다. 정했으면 null. */
    public String setStage(Player player, int stage) {
        StageRule rule = config.stage(stage);
        if (rule != null && rule.ascend()) {
            int level = stats.getLevel(player);
            if (level < rule.level()) return rule.level() + "레벨부터 할 수 있습니다.";
            // 더 높으면 이미 초월했다
            if (level == rule.level() && !stats.ascend(player)) {
                logger.severe("초월하지 못했습니다. config.yml의 " + stage + "단계 level을 RpgStat의 최고 레벨과 같게 해 주세요.");
                return "지금은 초월할 수 없습니다. 관리자에게 알려 주세요.";
            }
        }
        change(player, state(player).classId, stage);
        return null;
    }

    private void celebrate(Player player, StageRule rule) {
        String title = getTitle(player);
        player.sendTitle("§6" + title, "§7" + rule.stage() + "차 전직", 10, 70, 20);
        player.sendMessage("§a[직업] §f" + rule.stage() + "차 전직을 마치고 " + withSubject(title) + " 되었습니다.");
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0), 80, 0.5, 1, 0.5, 0.3);
        if (rule.broadcast() == null) return;
        Bukkit.broadcastMessage(rule.broadcast().replace("{title}(이)가", withSubject(title)).replace("{title}", title)
                .replace("{player}", player.getName()));
    }

    /** 1초마다 부른다. 조건을 채운 것을 알려 주는 공통 이벤트가 없다. */
    public void refresh(Player player) {
        if (!isLoaded(player) || !canAdvance(player)) return;
        StageRule rule = nextStage(player);
        State state = state(player);
        if (state.announced == rule.stage()) return;
        state.announced = rule.stage();
        if (rule.auto()) {
            String problem = advance(player, rule.stage());
            if (problem != null) player.sendMessage("§c[직업] " + problem);
        } else {
            player.sendMessage("§a[직업] §f조건을 모두 채웠습니다. §e" + rule.stage() + "차 전직 " + definition(player).title(rule.stage()) + " §7/직업");
        }
    }

    // ==========================================
    // 문구
    // ==========================================

    /** "전사가", "울프헤딘이"처럼 받침에 맞는 조사를 붙인다. */
    static String withSubject(String word) {
        char last = word.charAt(word.length() - 1);
        boolean hasFinal = last >= '가' && last <= '힣' && (last - '가') % 28 != 0;
        return word + (hasFinal ? "이" : "가");
    }
}
