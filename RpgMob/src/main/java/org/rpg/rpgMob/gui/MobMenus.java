package org.rpg.rpgMob.gui;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.ChoiceMenu;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.FileListMenu;
import org.rpg.rpgCore.settings.Node;
import org.rpg.rpgCore.settings.SectionListMenu;
import org.rpg.rpgCore.settings.SectionType;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgMob.RpgMob;
import org.rpg.rpgMob.content.ExpTable;
import org.rpg.rpgMob.content.MobFiles;
import org.rpg.rpgMob.ground.Spot;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 몬스터, 사냥터, 경험치 설정을 고치는 창들. */
public final class MobMenus {

    private static final int MAX_LEVEL = 1000;
    private static final int MAX_MOBS = 500;
    private static final int MAX_RESPAWN = 86_400;
    private static final int MAX_BASE = 1_000_000;
    private static final int MAX_MULTIPLIER = 1000;
    private static final int PARTY_SIZE = 8;
    private static final Pattern GROUND_ID = Pattern.compile("[a-z0-9_]+");
    private static final Pattern LEVEL_RANGE = Pattern.compile("(\\d{1,4})\\s*~\\s*(\\d{1,4})\\s+(\\d{1,4}(?:\\.\\d+)?)");

    private final RpgMob plugin;
    private final MobFiles files;
    private final RpgStatApi stats;
    private final Editing editing;

    public MobMenus(RpgMob plugin, RpgCoreApi core, RpgStatApi stats, MobFiles files) {
        this.plugin = plugin;
        this.files = files;
        this.stats = stats;
        this.editing = new Editing(plugin, core, "rpgmob.admin");
    }

    public SettingsPage page() {
        return SettingsPage.of(plugin, editing.core(), "몬스터, 사냥터, 경험치", Material.ZOMBIE_HEAD, "rpgmob.admin", files.config(), files::reload, configFields(),
                "몬스터의 스탯과 드롭, 사냥터, 경험치표");
    }

    // ==========================================
    // 바로 여는 창
    // ==========================================

    public void openSettings(Player player) {
        editing.core().openSettings(player, plugin.getName());
    }

    /** @throws IllegalArgumentException 없는 몬스터면 */
    public void openMob(Player player, String id) {
        SectionListMenu.edit(player, editing, files.mobs().home(id), mobType(), id, null);
    }

    /** @throws IllegalArgumentException 없는 사냥터면 */
    public void openGround(Player player, String id) {
        SectionListMenu.edit(player, editing, files.grounds().home(id), groundType(), id, null);
    }

    /** @throws IllegalArgumentException 없는 몬스터면 */
    public void openMobDrops(Player player, String id) {
        openDrops(player, files.mobs().home(id).entry(id), id, null);
    }

    /** @throws IllegalArgumentException 없는 사냥터면 */
    public void openGroundDrops(Player player, String id) {
        openDrops(player, files.grounds().home(id).entry(id), id, null);
    }

    private void openDrops(Player player, Node node, String title, Runnable back) {
        new DropMenu(editing, plugin.items(), "§8드롭: " + title, node, back).open(player);
    }

    // ==========================================
    // config.yml
    // ==========================================

    private List<Field> configFields() {
        List<Field> levelGap = List.of(
                Fields.integer("free", "줄지 않는 레벨 차이", 10, 0, MAX_LEVEL),
                Fields.decimal("per-level", "차이 1마다 줄어드는 양(%)", 10, 1, 0, 100),
                Fields.decimal("max", "최대로 줄어드는 양(%)", 80, 5, 0, 100),
                Fields.toggle("check-member-level", "받는 사람의 레벨도 보기", true, "파티의 가장 높은 레벨과 받는 사람의", "레벨 중 차이가 큰 쪽을 씁니다."));
        List<Field> loot = List.of(
                Fields.choice("delivery", "전리품을 주는 방법", "inventory", () -> Fields.options("inventory", "주인의 인벤토리에 바로", "ground", "주인 없이 땅에")),
                Fields.toggle("message", "얻은 아이템을 채팅으로 알리기", true));
        List<Field> luck = List.of(
                Fields.decimal("rare-chance", "희귀 드롭의 확률(%)", 0.5, 0.1, 0, 100, "원래 확률에 곱해서 늘립니다."),
                Fields.decimal("extra-material", "재료를 하나 더 얻을 확률(%)", 0.3, 0.1, 0, 100),
                Fields.decimal("money", "돈(%)", 0.2, 0.1, 0, 100));
        return List.of(
                Fields.link("몬스터", Material.ZOMBIE_HEAD, (player, back) ->
                        new FileListMenu(editing, "§8몬스터 파일", files.mobs()::files, this::mobType, back).open(player), "역할, 레벨, 드롭을 고칩니다."),
                Fields.link("MythicMobs 몬스터 등록", Material.SPAWNER, this::register, "MythicMobs에 만든 몬스터를 골라", "RPG 스탯과 드롭을 붙입니다."),
                Fields.link("사냥터", Material.GRASS_BLOCK, (player, back) ->
                        new SectionListMenu(editing, "§8사냥터", grounds(), groundType(), back).open(player), "구역, 몬스터가 나오는 자리, 드롭을 고칩니다."),
                Fields.link("경험치표", Material.EXPERIENCE_BOTTLE, (player, back) ->
                        new SettingsMenu(editing, "§8경험치표", files.levels(), this::levelFields, back).open(player), "레벨마다 필요한 경험치입니다."),
                Fields.page("stats", "몬스터의 기본 스탯", Material.IRON_SWORD, statFields(), "여기에 역할과 몬스터의 배율을 곱합니다."),
                Fields.entries("roles", "역할", Material.ARMOR_STAND, roleType(), "근접, 단단, 정예처럼 몬스터를 나눕니다."),
                Fields.page("exp", "몬스터의 경험치", Material.EXPERIENCE_BOTTLE, curve(10, 3)),
                Fields.page("money", "몬스터의 돈", Material.GOLD_INGOT, curve(5, 1)),
                Fields.page("level-gap", "레벨 차이", Material.LADDER, levelGap, "차이가 크면 보상이 줄어듭니다."),
                Fields.decimal("party.share-range", "경험치를 나누는 거리(칸)", 50, 5, 0, 1000, "사냥터 밖에서 잡았을 때만 봅니다."),
                Fields.page("party.bonus", "파티 경험치 보너스(%)", Material.PLAYER_HEAD, partyFields(), "나누기 전에 더합니다."),
                Fields.page("loot", "전리품", Material.CHEST, loot),
                Fields.page("luck", "행운 1마다", Material.RABBIT_FOOT, luck),
                Fields.decimal("owner-seconds", "주인을 기억하는 시간(초)", 3, 0.5, 0, 600, "다시 때릴 때마다 새로 셉니다."),
                Fields.integer("idle-seconds", "자리 비움으로 보는 시간(초)", 180, 1, 86_400, "움직이지 않으면 보상을 막습니다."),
                Fields.integer("max-total-mobs", "서버 전체의 몬스터 수", 150, 0, 10_000, "사냥터에서 나오는 것만 막습니다."),
                Fields.toggle("exp-bar", "경험치 바에 RPG 레벨 보이기", true, "RpgHud가 켜져 있으면 쓰지 않습니다.", "/서버설정의 화면과 리소스팩에서 고칩니다."),
                Fields.toggle("ground-title", "사냥터에 들어갈 때 이름 보이기", true));
    }

    private static List<Field> curve(double base, double perLevel) {
        return List.of(
                Fields.decimal("base", "1레벨의 값", base, 1, 0, MAX_BASE),
                Fields.decimal("per-level", "레벨마다", perLevel, 0.1, 0, MAX_BASE));
    }

    private static List<Field> statFields() {
        List<Field> fields = new ArrayList<>();
        for (DetailStat stat : DetailStat.values()) fields.add(Fields.page(stat.id(), stat.displayName(), Material.PAPER, curve(0, 0)));
        return fields;
    }

    private static List<Field> partyFields() {
        List<Field> fields = new ArrayList<>();
        for (int members = 2; members <= PARTY_SIZE; members++) {
            fields.add(Fields.optional(String.valueOf(members), members + "명", 1, 0, 1000, "더 적은 인원의 값"));
        }
        return fields;
    }

    private SectionType roleType() {
        return new SectionType("역할", (id, now) -> Menu.button(now.getBoolean("elite") ? Material.WITHER_SKELETON_SKULL : Material.ARMOR_STAND,
                "§b" + now.getString("name", id), Fields.summary(roleFields(), now)), now -> roleFields(), draft -> draft.set("name", "새 역할"),
                List.of("§7이 역할을 쓰는 몬스터가 있으면 지워지지 않습니다."));
    }

    private List<Field> roleFields() {
        List<Field> fields = new ArrayList<>(List.of(
                Fields.required("name", "이름", "새 역할"),
                Fields.toggle("elite", "정예", false, "사냥터의 공통 드롭이 나오지 않고", "몬스터 수 한도에 넣지 않습니다.")));
        fields.addAll(multipliers());
        return fields;
    }

    /** 기본 스탯에 있는 것만 곱할 수 있다. */
    private List<Field> multipliers() {
        List<Field> fields = new ArrayList<>();
        files.settings().stats().forEach((stat, curve) -> {
            if (curve.base() > 0 || curve.perLevel() > 0) fields.add(Fields.decimal("stats." + stat.id(), stat.displayName() + " 배율", 1, 0.1, 0, MAX_MULTIPLIER));
        });
        fields.add(Fields.decimal("exp", "경험치 배율", 1, 0.1, 0, MAX_MULTIPLIER));
        fields.add(Fields.decimal("money", "돈 배율", 1, 0.1, 0, MAX_MULTIPLIER));
        return fields;
    }

    // ==========================================
    // 몬스터
    // ==========================================

    private SectionType mobType() {
        return new SectionType("몬스터", this::mobIcon, now -> mobFields(), this::fillMob,
                List.of("§7RPG 스탯과 드롭만 지웁니다.", "§7MythicMobs의 몬스터는 그대로입니다.")).checking(id -> {
            if (!plugin.spawns().engine().exists(id)) {
                throw new IllegalArgumentException("MythicMobs에 없는 몬스터입니다: " + id + ". MythicMobs에 먼저 만들거나, 이전 창의 'MythicMobs 몬스터 등록'에서 골라 주세요.");
            }
        });
    }

    private ItemStack mobIcon(String id, ConfigurationSection now) {
        List<String> lore = new ArrayList<>(Fields.summary(mobFields(), now));
        boolean exists = plugin.spawns().engine().exists(id);
        if (!exists) lore.add("§cMythicMobs에 없어서 나오지 않습니다.");
        return Menu.button(exists ? Material.ZOMBIE_HEAD : Material.BARRIER, "§b" + id, lore);
    }

    private void fillMob(ConfigurationSection draft) {
        draft.set("role", files.settings().roles().keySet().stream().findFirst().orElse(""));
        draft.set("level", List.of(1, 10));
    }

    private List<Field> mobFields() {
        List<Field> fields = new ArrayList<>(List.of(
                Fields.choice("role", "역할", null, this::roleNames),
                Fields.range("level", "레벨", 1, MAX_LEVEL, "/몬스터관리 소환으로 부를 때 씁니다.", "사냥터에서는 사냥터의 레벨로 나옵니다."),
                Fields.choice("attack-kind", "기본 공격", "physical", () -> Fields.options("physical", "물리", "magic", "마법")),
                Fields.button(Material.CHEST, "드롭", MobMenus::dropCount,
                        (menu, player) -> openDrops(player, menu.node(), "몬스터", menu.returnTo(player)), "이 몬스터만 떨어뜨리는 것입니다."),
                Fields.choices("immune", "걸리지 않는 효과", this::effects)));
        fields.addAll(multipliers());
        return fields;
    }

    private static List<String> dropCount(ConfigurationSection now) {
        return List.of("§f" + Sections.list(now, "drops").size() + "개");
    }

    private Map<String, String> roleNames() {
        Map<String, String> result = new LinkedHashMap<>();
        files.settings().roles().values().forEach(role -> result.put(role.id(), role.name()));
        return result;
    }

    private Map<String, String> effects() {
        Map<String, String> result = new LinkedHashMap<>(Fields.options("control", "속박과 기절 전체", "damage-over-time", "지속 피해 전체"));
        result.putAll(stats.getBuffNames());
        return result;
    }

    /** MythicMobs에는 있고 아직 등록하지 않은 몬스터를 고른다. */
    private void register(Player player, Runnable back) {
        Map<String, String> names = new LinkedHashMap<>();
        plugin.spawns().engine().names().stream().filter(name -> files.mobs().get(name) == null && !name.contains(".")).sorted().forEach(name -> names.put(name, name));
        if (names.isEmpty()) throw new IllegalArgumentException("등록할 몬스터가 없습니다. MythicMobs에 몬스터를 먼저 만들어 주세요.");
        new ChoiceMenu(plugin, "§8등록할 몬스터", names, id -> {
            if (editing.run(player, () -> files.addMob(id, this::fillMob))) SectionListMenu.edit(player, editing, files.mobs().home(id), mobType(), id, back);
        }, back).open(player);
    }

    // ==========================================
    // 사냥터
    // ==========================================

    /** 사냥터는 grounds.yml 하나에 모두 적는다. */
    private ConfigFile grounds() {
        return files.grounds().files().values().iterator().next();
    }

    private SectionType groundType() {
        List<Field> limits = List.of(
                Fields.integer("base", "혼자 있을 때", 20, 0, MAX_MOBS),
                Fields.integer("per-player", "한 명 늘 때마다", 5, 0, MAX_MOBS),
                Fields.integer("limit", "최대", 50, 0, MAX_MOBS));
        List<Field> fields = List.of(
                Fields.required("name", "이름", "새 사냥터"),
                Fields.range("level", "권장 레벨", 1, MAX_LEVEL, "들어갈 때 이름과 함께 보여 줍니다."),
                Fields.area("area", "구역", "이 안에서 나온 몬스터만 공통 드롭을 줍니다."),
                Fields.entries("spots", "몬스터가 나오는 자리", Material.TRIAL_SPAWNER, spotType(), "자리마다 가운데에서 7×7칸 안에만 나옵니다."),
                Fields.page("max-mobs", "일반 몬스터의 수", Material.ZOMBIE_HEAD, limits, "정예는 세지 않습니다."),
                Fields.button(Material.CHEST, "공통 드롭", MobMenus::dropCount,
                        (menu, player) -> openDrops(player, menu.node(), "사냥터", menu.returnTo(player)), "이곳의 일반 몬스터가 모두 떨어뜨립니다."));
        return new SectionType("사냥터", (id, now) -> Menu.button(Material.GRASS_BLOCK, "§b" + now.getString("name", id), Fields.summary(fields, now)),
                now -> fields, draft -> {
            draft.set("name", "새 사냥터");
            draft.set("level", List.of(1, 10));
            draft.set("max-mobs.base", 20);
            draft.set("max-mobs.per-player", 5);
            draft.set("max-mobs.limit", 50);
        }, List.of("§7몬스터가 나오는 자리와 드롭도 지워집니다.")).checking(id -> {
            if (!GROUND_ID.matcher(id).matches()) throw new IllegalArgumentException("사냥터의 이름에는 영어 소문자, 숫자, _만 쓸 수 있습니다. 화면에 보이는 이름은 만든 뒤에 따로 정합니다.");
        });
    }

    private SectionType spotType() {
        List<Field> mobs = files.mobs().all().stream().map(def -> Fields.optional(def.id(), def.id() + " §7" + def.role().name() + " " + def.minLevel() + "~" + def.maxLevel(),
                1, 0, Spot.MAX_MOBS, "나오지 않음")).toList();
        List<Field> fields = List.of(
                Fields.place("place", "가운데", "여기에서 7×7칸 안에 나옵니다."),
                Fields.range("level", "몬스터의 레벨", 1, MAX_LEVEL),
                Fields.page("mobs", "나오는 몬스터", Material.ZOMBIE_HEAD, mobs, "한 명이 있을 때의 수입니다.", "모두 합쳐 " + Spot.MAX_MOBS + "마리까지 놓을 수 있습니다."),
                Fields.integer("per-player", "한 명 늘 때마다 더 나오는 수", 0, 0, Spot.MAX_MOBS, "모두 합쳐 " + Spot.MAX_MOBS + "마리를 넘지 않습니다."),
                Fields.integer("respawn", "다시 나오는 시간(초)", Spot.DEFAULT_RESPAWN, 1, MAX_RESPAWN, "죽은 뒤부터 셉니다."));
        return new SectionType("자리", (id, now) -> Menu.button(Material.TRIAL_SPAWNER, "§b" + id, Fields.summary(fields, now)), fields, draft -> draft.set("level", List.of(1, 10)));
    }

    // ==========================================
    // 경험치표
    // ==========================================

    private List<Field> levelFields(ConfigurationSection now) {
        int last = lastLevel(now);
        List<Field> fields = new ArrayList<>(List.of(
                Fields.button(Material.LADDER, "표의 마지막 레벨", ignored -> List.of("§f" + last), (menu, player) ->
                        ask(menu, player, "마지막 레벨을 입력하세요. 늘리면 앞의 흐름대로 채웁니다.", text -> resize(menu.node(), text)), "마지막 레벨에서는 경험치가 쌓이지 않습니다."),
                Fields.button(Material.ANVIL, "여러 레벨에 배율 곱하기", ignored -> List.of(), (menu, player) ->
                        ask(menu, player, "레벨과 배율을 입력하세요. 예: 1~50 1.2", text -> multiply(menu.node(), text)), "레벨업 속도를 한 번에 바꿉니다.")));
        for (int level = 1; level <= last; level++) {
            fields.add(Fields.integer(String.valueOf(level), level + "레벨에서 " + (level + 1) + "레벨까지", ExpTable.suggested(level), 1, Integer.MAX_VALUE));
        }
        return fields;
    }

    private static void ask(SettingsMenu menu, Player player, String question, Consumer<String> answer) {
        menu.ask(player, question, answer);
    }

    private static int lastLevel(ConfigurationSection table) {
        int last = 0;
        while (table.contains(String.valueOf(last + 1))) last++;
        return last;
    }

    private static void resize(Node node, String text) {
        if (!text.matches("\\d{1,4}") || Integer.parseInt(text) < 1 || Integer.parseInt(text) > MAX_LEVEL) {
            throw new IllegalArgumentException("1부터 " + MAX_LEVEL + "까지의 숫자를 입력해 주세요: " + text);
        }
        int next = Integer.parseInt(text);
        node.change(table -> {
            int last = lastLevel(table);
            for (int level = last; level > next; level--) table.set(String.valueOf(level), null);
            for (int level = last + 1; level <= next; level++) table.set(String.valueOf(level), follow(table, level));
        });
    }

    /** 앞의 세 레벨에서 늘어난 만큼을 이어 간다. */
    private static long follow(ConfigurationSection table, int level) {
        if (level <= 3) return ExpTable.suggested(level);
        long before = table.getLong(String.valueOf(level - 1));
        long step = before - table.getLong(String.valueOf(level - 2));
        long growth = step - (table.getLong(String.valueOf(level - 2)) - table.getLong(String.valueOf(level - 3)));
        return Math.clamp(before + Math.max(0, step + growth), 1, Integer.MAX_VALUE);
    }

    private static void multiply(Node node, String text) {
        Matcher matcher = LEVEL_RANGE.matcher(text);
        if (!matcher.matches()) throw new IllegalArgumentException("1~50 1.2처럼 적어 주세요: " + text);
        int from = Integer.parseInt(matcher.group(1));
        int to = Integer.parseInt(matcher.group(2));
        double multiplier = Double.parseDouble(matcher.group(3));
        node.change(table -> {
            if (from < 1 || to > lastLevel(table) || from > to) throw new IllegalArgumentException("표에 없는 레벨입니다: " + from + "~" + to);
            for (int level = from; level <= to; level++) {
                String key = String.valueOf(level);
                table.set(key, Math.clamp(Math.round(table.getLong(key) * multiplier), 1, Integer.MAX_VALUE));
            }
        });
    }
}
