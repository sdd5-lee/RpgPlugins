package org.rpg.rpgQuest.edit;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgCore.settings.ChoiceMenu;
import org.rpg.rpgCore.settings.ElementType;
import org.rpg.rpgCore.settings.EntryKind;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Names;
import org.rpg.rpgQuest.content.Quest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 고칠 수 있는 항목의 종류와 칸. */
final class Kinds {

    private static final int MAX_LEVEL = 1000;
    private static final int MAX_AMOUNT = 1_000_000;
    private static final int WORLD_LIMIT = 30_000_000;

    private final Editor editor;
    private final Content content;
    private final Names names;
    private final Kind quests;
    private final Kind npcs;
    private final List<Kind> all;

    Kinds(Editor editor) {
        this.editor = editor;
        this.content = editor.content();
        this.names = content.names();
        quests = new Kind("퀘스트", Material.WRITABLE_BOOK, "퀘스트를 만들고 다음 퀘스트로 잇습니다.", content.quests(), "quest", this::questFields, (section, name) -> {
        });
        npcs = new Kind("인물", Material.PLAYER_HEAD, "대화하고 퀘스트를 주는 NPC", content.npcs(), "npc", this::npcFields, (section, name) -> section.set("name", name));
        all = List.of(quests, npcs,
                new Kind("장소", Material.COMPASS, "퀘스트와 도감에 쓰는 장소", content.places(), "place", this::placeFields, (section, name) -> section.set("name", name)),
                new Kind("세계", Material.GRASS_BLOCK, "메인 퀘스트로 여는 세계", content.worlds(), "world", this::worldFields, (section, name) -> section.set("name", name)),
                new Kind("포털", Material.ENDER_EYE, "다른 세계로 보내는 자리", content.portals(), "portal", this::portalFields, this::fillPortal),
                new Kind("종족", Material.WHITE_BANNER, "유저가 한 편이 될 수 있는 종족", content.factions(), "faction", this::factionFields, (section, name) -> section.set("name", name)),
                new Kind("도감 묶음", Material.BOOKSHELF, "도감의 쪽과 채운 만큼 주는 보상", content.groups(), "group", this::groupFields, (section, name) -> section.set("name", name)),
                new Kind("도감 항목", Material.KNOWLEDGE_BOOK, "몬스터, 보스, 신화 이야기", content.entries(), "entry", this::entryFields, this::fillEntry));
    }

    Kind quests() {
        return quests;
    }

    Kind npcs() {
        return npcs;
    }

    List<Kind> all() {
        return all;
    }

    // ==========================================
    // 고를 수 있는 것
    // ==========================================

    private static <E> Map<String, String> options(E[] values, Function<E, String> id, Function<E, String> name) {
        return Arrays.stream(values).collect(Collectors.toMap(id, name, (a, b) -> a, LinkedHashMap::new));
    }

    /** 등록된 몬스터. 아직 만들지 않은 몬스터도 도감에 있으면 나온다. */
    private Map<String, String> mobs() {
        Set<String> ids = new TreeSet<>(editor.plugin().mobs().ids());
        ids.addAll(targets(CodexEntry.Trigger.MOB));
        return editor.labels(ids, names::mob);
    }

    private Map<String, String> bosses() {
        return editor.labels(targets(CodexEntry.Trigger.BOSS), names::boss);
    }

    private List<String> targets(CodexEntry.Trigger trigger) {
        return content.entries().all().stream().filter(entry -> entry.trigger() == trigger).map(CodexEntry::target).distinct().toList();
    }

    private Map<String, String> places() {
        return editor.labels(content.places().ids(), names::place);
    }

    private Map<String, String> npcNames() {
        return editor.labels(content.npcs().ids(), names::npc);
    }

    private Map<String, String> worlds() {
        return editor.labels(content.worlds().ids(), names::world);
    }

    /** 고르지 않아도 되는 칸에 쓴다. 파일에는 빈 글자로 남고, 읽을 때 없는 것으로 본다. */
    private static Map<String, String> orNothing(Map<String, String> options) {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("", "없음");
        result.putAll(options);
        return result;
    }

    // ==========================================
    // 퀘스트
    // ==========================================

    private List<Field> questFields(String id, ConfigurationSection now) {
        return List.of(
                Fields.text("name", "이름", null),
                chain(id),
                Fields.choice("giver", "주는 인물", Quest.MENU, () -> {
                    Map<String, String> options = Fields.options(Quest.MENU, "/퀘스트 창에서 받기", Quest.AUTO, "조건이 되면 저절로 시작");
                    options.putAll(npcNames());
                    return options;
                }),
                Fields.choice("turn-in", "끝내는 곳", Quest.SAME, () -> {
                    Map<String, String> options = Fields.options(Quest.SAME, "받은 곳과 같음", Quest.MENU, "/퀘스트 창에서 완료", Quest.AUTO, "목표를 채우면 바로 완료");
                    options.putAll(npcNames());
                    return options;
                }),
                Fields.choice("kind", "종류", Quest.Kind.SIDE.id(), () -> options(Quest.Kind.values(), Quest.Kind::id, Quest.Kind::displayName),
                        "메인은 시간을 되돌리면 처음부터 다시 합니다."),
                Fields.integer("level", "받을 수 있는 레벨", 1, 1, MAX_LEVEL),
                objectives(id),
                Fields.rewards("rewards", "보상", "한 유저에게 한 번만 줍니다."),
                Buttons.lines(Material.WRITABLE_BOOK, "description", "설명", "/퀘스트 창에 나옵니다."),
                Buttons.lines(Material.OAK_SIGN, "offer", "받기 전 대화", "없으면 설명을 보여 줍니다."),
                Buttons.lines(Material.SPRUCE_SIGN, "progress", "하는 중 대화", "목표를 채우기 전에 말을 걸면 나옵니다."),
                Buttons.lines(Material.BIRCH_SIGN, "complete", "끝낼 때 대화"),
                Fields.conditions("conditions", "받는 조건", "레벨과 앞 퀘스트 말고 더 필요한 조건"),
                tryOut(id));
    }

    private Field chain(String id) {
        return Buttons.of(Material.LEAD, "§b이어지는 퀘스트", now -> {
            List<String> lore = new ArrayList<>();
            lore.add("§7앞: §f" + joined(content.after(id)));
            lore.add("§7다음: §f" + joined(content.nextIds(id)));
            lore.add("§e클릭하면 앞뒤 퀘스트를 잇거나 끊고, 넘어갑니다.");
            return lore;
        }, now -> content.after(id).isEmpty() ? null : "§7앞 퀘스트: §f" + joined(content.after(id)),
                (menu, player, click) -> new ChainMenu(editor, id, menu.returnTo(player)).open(player));
    }

    private String joined(List<String> quests) {
        return quests.isEmpty() ? "없음" : String.join(", ", quests.stream().map(names::quest).toList());
    }

    private Field objectives(String id) {
        return Buttons.of(Material.TARGET, "§b목표", now -> {
            List<String> lore = new ArrayList<>(objectiveTexts(id));
            if (lore.isEmpty()) lore.add("§c아직 없습니다. 하나 이상 넣어 주세요.");
            lore.add("§e클릭하면 엽니다.");
            return lore;
        }, now -> objectiveTexts(id).isEmpty() ? "§c목표가 없습니다" : String.join("§7, ", objectiveTexts(id)),
                (menu, player, click) -> new ObjectiveListMenu(menu, "objectives", this::objectiveFields, menu.returnTo(player)).open(player));
    }

    private List<String> objectiveTexts(String id) {
        Quest quest = content.quests().get(id);
        if (quest == null) return List.of();
        return quest.objectives().stream().map(objective -> "§f" + names.objective(objective) + (objective.amount() > 1 ? " " + objective.amount() : "")).toList();
    }

    private List<Field> objectiveFields(ConfigurationSection now) {
        Field amount = Fields.integer("amount", "개수", 1, 1, MAX_AMOUNT);
        List<Field> fields = new ArrayList<>(switch (now.getString("type", "")) {
            case "kill" -> List.of(Fields.choices("mobs", "몬스터", this::mobs, "고르지 않으면 아무 몬스터나 셉니다."), amount,
                    Fields.integer("min-level", "이 레벨 이상만", 1, 1, MAX_LEVEL), Fields.toggle("elite", "정예만", false));
            case "boss" -> List.of(Fields.choice("boss", "보스", null, this::bosses), amount);
            case "item" -> List.of(Fields.item("item", "아이템", "minecraft:bread", "끝낼 때 가져갑니다."), amount);
            case "visit" -> List.of(Fields.choice("place", "장소", null, this::places));
            case "talk" -> List.of(Fields.choice("npc", "인물", null, this::npcNames), Buttons.lines(Material.OAK_SIGN, "lines", "대사"));
            case "check" -> List.of(Buttons.condition("condition", "조건", "한 번 만족하면 채운 것으로 둡니다."));
            default -> List.<Field>of();
        });
        fields.add(Fields.text("text", "보일 문구", "", "비워 두면 저절로 만듭니다."));
        return fields;
    }

    private Field tryOut(String id) {
        return Buttons.of(Material.ENDER_PEARL, "§b시험해 보기", List.of("§e클릭: 조건 없이 나에게 시작", "§8오른쪽 클릭: 내 진행과 끝낸 기록 지우기"), (menu, player, click) -> {
            Quest quest = content.quests().get(id);
            if (quest == null || !editor.plugin().players().isLoaded(player)) throw new IllegalArgumentException("잠긴 퀘스트는 시작할 수 없습니다. 잘못된 곳을 먼저 고쳐 주세요.");
            if (click.isRightClick()) {
                editor.plugin().quests().forget(player, other -> other.id().equals(id));
                player.sendMessage("§a[퀘스트] 기록을 지웠습니다. 받은 보상 기록은 남아 있습니다.");
            } else {
                player.closeInventory();
                editor.plugin().quests().forceStart(player, quest);
            }
        });
    }

    // ==========================================
    // 인물
    // ==========================================

    private List<Field> npcFields(String id, ConfigurationSection now) {
        return List.of(
                Fields.text("name", "이름", null),
                Buttons.optionalSpot(Material.ARMOR_STAND, "at", "서 있는 곳", "내가 보는 쪽을 보고 섭니다.", "유저가 우클릭하면 대화합니다."),
                Fields.text("skin", "스킨", "", "모습을 빌릴 마인크래프트 계정의 이름"),
                Fields.list("warps", "이동 목록", Material.ENDER_PEARL, new ElementType("도착지", Material.ENDER_PEARL, warp -> warp.getString("name", ""), warp -> List.of(
                        Fields.text("name", "이름", null),
                        Buttons.spot("at", "도착할 곳", 1),
                        Fields.material("icon", "아이콘", Material.ENDER_PEARL),
                        Fields.conditions("conditions", "갈 수 있는 조건", "비워 두면 누구나 갑니다.")), draft -> draft.set("name", "도착지")),
                        "우클릭하면 목록이 나오고, 누르면 이동합니다.", "한 곳이면 목록 없이 바로 이동합니다."),
                Fields.entryList("actions", "우클릭하면 할 일", EntryKind.REWARD, List.of(), "명령어는 콘솔(관리자) 권한으로 실행합니다.", "명령어, 문구, 도감, 세계 열기, 종족 고르기만 됩니다."),
                Fields.integer("cooldown", "할 일을 다시 하기까지(초)", 0, 0, 86_400, "유저마다 따로 셉니다."),
                Fields.link("이 인물이 주는 퀘스트", Material.WRITABLE_BOOK, (player, back) -> editor.openQuestsOf(player, id, back), "여기서 만든 퀘스트는 이 인물이 줍니다."),
                Fields.list("talk", "평소 대화", Material.OAK_SIGN, new ElementType("대화", Material.OAK_SIGN, talk -> firstLine(talk), talk -> List.of(
                        Buttons.lines(Material.OAK_SIGN, "lines", "대사"),
                        Fields.conditions("conditions", "조건", "비워 두면 언제나 나옵니다."),
                        Fields.entryList("actions", "대화가 끝나면", EntryKind.REWARD, List.of(), "말을 걸 때마다 합니다.", "도감, 세계 열기, 종족 고르기, 문구, 명령어만 됩니다.")), draft -> {
                }), "퀘스트가 없을 때 위에서부터 조건이 맞는 첫 대화를 합니다."),
                Fields.conditions("visible", "보이는 조건", "만족하는 유저에게만 보입니다."));
    }

    private static String firstLine(ConfigurationSection talk) {
        List<String> lines = talk.getStringList("lines");
        return lines.isEmpty() ? "§8대사 없음" : lines.getFirst();
    }

    // ==========================================
    // 장소, 세계, 포털, 종족
    // ==========================================

    private List<Field> placeFields(String id, ConfigurationSection now) {
        List<Field> fields = new ArrayList<>(List.of(Fields.text("name", "이름", null), Buttons.spot("at", "위치", 10, "둘레 안에 들어오면 발견합니다.")));
        if (now.contains("at")) fields.add(Fields.decimal("at.radius", "둘레(블록)", 10, 1, 1, 500));
        return fields;
    }

    private List<Field> worldFields(String id, ConfigurationSection now) {
        return List.of(
                Fields.text("name", "이름", null),
                Fields.material("icon", "아이콘", Material.GRASS_BLOCK),
                Fields.text("levels", "보일 레벨", "", "예: 1~30"),
                Fields.toggle("open", "처음부터 열려 있음", false),
                Fields.toggle("ember", "불씨가 있음", false),
                Fields.areas("areas", "구역", "열지 않은 유저는 들어올 수 없습니다."),
                Buttons.of(Material.MAP, "§b지금 있는 월드 전체를 구역으로", List.of("§7정해 둔 구역은 지워집니다.", "§e클릭하면 바꿉니다."), Kinds::useWholeWorld),
                Buttons.spot("arrival", "도착하는 곳", 1, "포털로 오면 여기에 섭니다."),
                Fields.toggle("complete.monsters", "완성: 모든 몬스터 처치", false, "이 세계의 도감에 있는 몬스터입니다."),
                Fields.toggle("complete.boss", "완성: 보스 처치", false),
                Fields.rewards("complete-rewards", "완성 보상", "한 번만 줍니다."));
    }

    private static void useWholeWorld(SettingsMenu menu, Player player, ClickType click) {
        World world = player.getWorld();
        menu.change(player, section -> section.set("areas", List.of(Map.of("world", world.getName(),
                "from", List.of(-WORLD_LIMIT, world.getMinHeight(), -WORLD_LIMIT), "to", List.of(WORLD_LIMIT, world.getMaxHeight(), WORLD_LIMIT)))));
    }

    private List<Field> portalFields(String id, ConfigurationSection now) {
        List<Field> fields = new ArrayList<>(List.of(Fields.choice("to", "가는 세계", null, this::worlds), Buttons.spot("at", "위치", 2, "들어온 유저를 보냅니다.")));
        if (now.contains("at")) fields.add(Fields.decimal("at.radius", "둘레(블록)", 2, 0.5, 0.5, 50));
        return fields;
    }

    private void fillPortal(ConfigurationSection section, String name) {
        section.set("to", content.worlds().ids().stream().findFirst().orElseThrow(() -> new IllegalArgumentException("세계를 먼저 만들어 주세요.")));
    }

    private List<Field> factionFields(String id, ConfigurationSection now) {
        return List.of(
                Fields.text("name", "이름", null),
                Fields.material("icon", "아이콘", Material.WHITE_BANNER),
                Buttons.lines(Material.WRITABLE_BOOK, "description", "설명"),
                Fields.choices("mobs", "이 종족의 몬스터", this::mobs, "한 편이 되면 서로 싸우지 않습니다."),
                Fields.choice("boss", "이 종족의 왕", "", () -> orNothing(bosses())));
    }

    // ==========================================
    // 도감
    // ==========================================

    private static Field stages(String path, String name, String... help) {
        return Fields.list(path, name, Material.CHEST, new ElementType("단계", Material.CHEST, stage -> stage.getInt("percent") + "%", stage -> List.of(
                Fields.integer("percent", "채운 정도(%)", 100, 1, 100),
                Fields.rewards("rewards", "보상", "한 번만 줍니다.")), draft -> {
        }), help);
    }

    private List<Field> groupFields(String id, ConfigurationSection now) {
        return List.of(
                Fields.text("name", "이름", null),
                Fields.material("icon", "아이콘", Material.BOOK),
                Fields.choice("world", "세계", "", () -> orNothing(worlds()), "세계 완성을 셀 때 이 묶음의 몬스터와 보스를 봅니다."),
                stages("stages", "채운 만큼 주는 보상"));
    }

    private void fillEntry(ConfigurationSection section, String name) {
        section.set("name", name);
        section.set("group", content.groups().ids().stream().findFirst().orElseThrow(() -> new IllegalArgumentException("도감 묶음을 먼저 만들어 주세요.")));
        section.set("kind", CodexEntry.Kind.MONSTER.id());
        section.set("open", CodexEntry.Trigger.MOB.id());
    }

    private List<Field> entryFields(String id, ConfigurationSection now) {
        CodexEntry.Kind kind = Arrays.stream(CodexEntry.Kind.values()).filter(each -> each.id().equals(now.getString("kind"))).findFirst().orElse(CodexEntry.Kind.STORY);
        return List.of(
                Fields.text("name", "이름", null),
                Fields.choice("group", "묶음", null, () -> editor.labels(content.groups().ids(), names::group)),
                Fields.choice("kind", "종류", CodexEntry.Kind.STORY.id(), () -> options(CodexEntry.Kind.values(), CodexEntry.Kind::id, CodexEntry.Kind::displayName)),
                opening(id, kind.trigger()),
                Fields.conditions("conditions", "함께 필요한 조건", "비워 두면 바로 열립니다."),
                Buttons.lines(Material.WRITABLE_BOOK, "text", "이야기"),
                Fields.text("clue", "단서", "", "항목을 열기 전에 먼저 보여 줄 글"),
                Fields.choice("clue-place", "단서를 얻는 장소", "", () -> orNothing(places())),
                Fields.toggle("hidden", "숨은 항목", false, "발견할 때까지 보이지 않고, 채운 정도를 셀 때 뺍니다."),
                Fields.material("icon", "아이콘", kind.icon()));
    }

    /** 여는 방법과 그 대상을 한 번에 고른다. 따로 고르면 그 사이에 맞지 않는 짝이 된다. */
    private Field opening(String id, CodexEntry.Trigger fallback) {
        Map<String, String> triggers = options(CodexEntry.Trigger.values(), CodexEntry.Trigger::id, CodexEntry.Trigger::displayName);
        Function<ConfigurationSection, String> text = now -> {
            String open = now.getString("open", fallback.id());
            String target = now.getString("target", id);
            return triggers.getOrDefault(open, open) + switch (open) {
                case "mob" -> ": " + names.mob(target);
                case "boss" -> ": " + names.boss(target);
                case "place" -> ": " + names.place(target);
                case "npc" -> ": " + names.npc(target);
                default -> "";
            };
        };
        return Buttons.of(Material.TRIPWIRE_HOOK, "§b여는 방법", now -> List.of("§f" + text.apply(now), "§e클릭하면 고릅니다."), now -> "§7여는 방법: §f" + text.apply(now),
                (menu, player, click) -> new ChoiceMenu(menu.plugin(), "§8여는 방법", triggers, open -> chooseTarget(menu, player, open), menu.returnTo(player)).open(player));
    }

    private void chooseTarget(SettingsMenu menu, Player player, String open) {
        Map<String, String> targets = switch (open) {
            case "mob" -> mobs();
            case "boss" -> bosses();
            case "place" -> places();
            case "npc" -> npcNames();
            default -> null;
        };
        if (targets == null) {
            menu.change(player, section -> {
                section.set("open", open);
                section.set("target", null);
            });
            return;
        }
        new ChoiceMenu(menu.plugin(), "§8무엇으로 여나요?", targets, target -> menu.change(player, section -> {
            section.set("open", open);
            section.set("target", target);
        }), menu.returnTo(player)).open(player);
    }

    // ==========================================
    // config.yml
    // ==========================================

    List<Field> settings() {
        return List.of(
                Fields.integer("dialog.line-ticks", "대사 사이의 시간(틱)", 50, 1, 1200, "20틱이 1초입니다. 클릭하면 바로 넘어갑니다."),
                Fields.decimal("dialog.range", "대화가 끊기는 거리(블록)", 8, 1, 1, 100),
                Fields.toggle("codex.show-text", "새 도감의 이야기를 채팅에 보이기", true),
                Fields.rewards("ember-rewards", "불씨 하나를 끈 보상", "불씨마다 한 번만 줍니다."),
                stages("codex.all-stages", "모든 도감을 채운 보상"),
                ending("endings.rebirth", "결말 1: 시간이 되돌아감", "불씨가 모자란 채로 마지막 보스를 쓰러뜨렸을 때"),
                ending("endings.hero", "결말 2: 세계를 구함", "불씨를 모두 끄고 쓰러뜨렸을 때"));
    }

    private static Field ending(String path, String name, String help) {
        return Fields.page(path, name, Material.NETHER_STAR, List.of(
                Fields.text("title", "큰 글자", ""),
                Buttons.lines(Material.OAK_SIGN, "lines", "문구"),
                Fields.rewards("rewards", "보상", "한 번만 줍니다.")), help);
    }
}
