package org.rpg.rpgDungeon.edit;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgCore.settings.ElementType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgDungeon.content.Content;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.content.Puzzle;
import org.rpg.rpgDungeon.run.Services;
import org.rpg.rpgItem.api.Grade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 고칠 수 있는 항목의 종류와 칸. */
final class Kinds {

    private static final int MAX_LEVEL = 1000;
    private static final String ITEM_PREFIX = "rpgitem:";

    private final Editor editor;
    private final Content content;
    private final Services services;
    private final List<Kind> all;

    Kinds(Editor editor) {
        this.editor = editor;
        this.content = editor.content();
        this.services = editor.plugin().services();
        all = List.of(
                new Kind("던전", Material.END_PORTAL_FRAME, "들어갈 수 있는 던전. 방과 보스, 인원, 조건을 정합니다.", content.dungeons(), "dungeon", this::dungeonFields, (section, name) -> section.set("name", name)),
                new Kind("보스", Material.DRAGON_HEAD, "공격, 스킬, 기믹, 보상", content.bosses(), "boss", new BossFields(this)::fields, this::fillBoss),
                new Kind("방", Material.CHISELED_STONE_BRICKS, "맵에서 복사할 구역과 자리", content.rooms(), "room", this::roomFields, (section, name) -> section.set("name", name)));
    }

    List<Kind> all() {
        return all;
    }

    // ==========================================
    // 고를 수 있는 것
    // ==========================================

    static <E> Map<String, String> options(E[] values, Function<E, String> id, Function<E, String> name) {
        return Arrays.stream(values).collect(Collectors.toMap(id, name, (a, b) -> a, LinkedHashMap::new));
    }

    /** 고르지 않아도 되는 칸에 쓴다. 파일에는 빈 글자로 남고, 읽을 때 없는 것으로 본다. */
    static Map<String, String> orNothing(Map<String, String> options) {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("", "없음");
        result.putAll(options);
        return result;
    }

    Map<String, String> mobs() {
        return services.mobs().getMobIds().stream().sorted().collect(Collectors.toMap(Function.identity(), Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    Map<String, String> buffs() {
        return services.stats().getBuffNames();
    }

    /** RpgItem의 모든 아이템. */
    Map<String, String> items() {
        Map<String, String> result = new LinkedHashMap<>();
        for (String id : services.items().getIds().stream().sorted().toList()) {
            List<ItemStack> made = services.items().createItems(id, 1);
            String name = made.isEmpty() || made.getFirst().getItemMeta() == null ? "" : made.getFirst().getItemMeta().getDisplayName();
            result.put(ITEM_PREFIX + id, name.isEmpty() ? id : ChatColor.stripColor(name));
        }
        return result;
    }

    private Map<String, String> labels(DefinitionStore<?> store) {
        Kind kind = all.stream().filter(each -> each.store() == store).findFirst().orElseThrow();
        return store.ids().stream().collect(Collectors.toMap(Function.identity(), id -> editor.label(kind, id), (a, b) -> a, LinkedHashMap::new));
    }

    // ==========================================
    // 던전
    // ==========================================

    private List<Field> dungeonFields(String id, ConfigurationSection now) {
        String kind = now.getString("kind", Dungeon.Kind.BOSS.id());
        List<Field> fields = new ArrayList<>(List.of(
                Fields.text("name", "이름", null),
                Fields.choice("kind", "종류", Dungeon.Kind.BOSS.id(), () -> options(Dungeon.Kind.values(), Dungeon.Kind::id, Dungeon.Kind::displayName),
                        "보스 던전: 하루 보상 횟수를 세고, 깬 뒤 바로 다시 도전합니다.", "불씨: 깨면 정한 세계의 불씨를 끕니다.", "시험: 통과한 기록을 한 번 남깁니다."),
                Fields.material("icon", "아이콘", Material.DRAGON_HEAD),
                Fields.lines("description", "설명"),
                Fields.choice("room", "방", "", () -> orNothing(labels(content.rooms()))),
                Buttons.range(Material.PLAYER_HEAD, "players", "인원", "명", kind.equals("boss") ? 4 : 1, kind.equals("trial") ? 1 : 8, "들어갈 수 있는 인원입니다."),
                Fields.text("levels", "보일 레벨", "", "예: 25~30"),
                Buttons.gate("gate", "입구", "정하면 파티가 모두 근처에 모여야 들어갑니다.", "정하지 않으면 어디서나 들어갑니다."),
                Fields.conditions("conditions", "들어가는 조건"),
                Fields.choice("boss", "보스", "", () -> orNothing(labels(content.bosses()))),
                Fields.list("waves", "보스 전에 나오는 무리", Material.ZOMBIE_HEAD, new ElementType("무리", Material.ZOMBIE_HEAD,
                        wave -> wave.getInt("count", 1) + "마리, " + wave.getInt("level", 1) + "레벨", wave -> List.of(
                        Fields.choices("mobs", "몬스터", this::mobs, "여러 개면 차례로 돌아가며 나옵니다."),
                        Fields.integer("count", "수", 1, 1, 50),
                        Fields.integer("level", "레벨", 1, 1, MAX_LEVEL)), this::fillWave), "모두 쓰러뜨리면 다음 무리가 나옵니다."),
                Buttons.page(Material.AMETHYST_CLUSTER, "puzzle", "퍼즐", this::puzzleFields, "싸우는 대신 풀 수 있습니다."),
                Fields.integer("minutes", "제한 시간(분)", 0, 0, 600, "0이면 없습니다.")));
        if (kind.equals(Dungeon.Kind.EMBER.id())) fields.add(Fields.text("world", "불씨의 세계", null, "RpgQuest의 세계 이름입니다. 예: midgard"));
        if (!kind.equals(Dungeon.Kind.BOSS.id())) {
            fields.add(Fields.text("record", "남길 기록", "", "깬 유저에게 한 번만 남기는 이름입니다.", "초월 시험은 trial:ascension입니다."));
            fields.add(Fields.rewards("rewards", "기록과 함께 주는 보상", "한 번만 줍니다."));
        }
        fields.add(Fields.toggle("ragnarok", "결말을 정하는 던전", false, "깨면 끈 불씨에 따라 결말이 나옵니다."));
        fields.add(Buttons.of(Material.ENDER_PEARL, "§b혼자 시험해 보기", List.of("§7인원, 조건, 입구를 보지 않고 들어갑니다.", "§e클릭: 전투 · 오른쪽 클릭: 퍼즐"), (menu, player, click) -> {
            Dungeon dungeon = content.dungeons().get(id);
            if (dungeon == null) throw new IllegalArgumentException("잠긴 던전입니다. 잘못된 곳을 먼저 고쳐 주세요.");
            player.closeInventory();
            editor.plugin().entrance().request(player, dungeon, click.isRightClick(), true, true);
        }));
        return fields;
    }

    private void fillWave(ConfigurationSection wave) {
        wave.set("mobs", List.of(firstMob()));
        wave.set("count", 1);
        wave.set("level", 1);
    }

    private String firstMob() {
        return mobs().keySet().stream().findFirst().orElseThrow(() -> new IllegalArgumentException("RpgMob에 몬스터를 먼저 만들어 주세요."));
    }

    private void fillBoss(ConfigurationSection section, String name) {
        section.set("name", name);
        section.set("mob", firstMob());
    }

    private List<Field> puzzleFields(ConfigurationSection puzzle) {
        List<Field> fields = new ArrayList<>(List.of(Fields.choice("type", "종류", null, () -> options(Puzzle.Type.values(), Puzzle.Type::id, Puzzle.Type::displayName))));
        String type = puzzle.getString("type", "");
        if (type.isEmpty()) return fields;
        fields.add(Fields.text("text", "하는 방법", "", "비워 두면 종류에 맞는 설명이 나옵니다."));
        fields.add(Fields.text("spots", "자리의 이름", "", type.equals("path") ? "첫 줄 가운데의 자리입니다. 비워 두면 방 가운데에 놓습니다." : "방에서 정한 자리의 이름입니다. 비워 두면 가운데 둘레에 놓습니다."));
        fields.add(Fields.material("block", type.equals("path") ? "발판의 블록" : "장치의 블록", null, type.equals("path") ? "비워 두면 회색 콘크리트입니다." : "비워 두면 맵에 있는 블록을 그대로 씁니다."));
        fields.add(Fields.decimal("percent", "틀렸을 때 피해(%)", 10, 1, 0, 100));
        if (!type.equals("quiz") && !type.equals("path")) {
            fields.add(Fields.integer("count", "장치 수", 6, 2, 20, "자리를 정하지 않았을 때 씁니다."));
            fields.add(Fields.decimal("distance", "가운데에서의 거리", 9, 0.5, 2, 60, "자리를 정하지 않았을 때 씁니다."));
        }
        switch (type) {
            case "order" -> fields.add(rounds());
            case "quiz" -> {
                fields.add(Fields.integer("need", "이어서 맞힐 수", 3, 1, 50));
                fields.add(Fields.list("questions", "문제", Material.BOOK, new ElementType("문제", Material.BOOK, question -> question.getString("ask", ""), question -> List.of(
                        Fields.text("ask", "문제", null), Fields.texts("answers", "답", "첫 번째가 맞는 답입니다. 보여 줄 때는 섞입니다.")), draft -> {
                    draft.set("ask", "새 문제");
                    draft.set("answers", List.of("맞는 답", "틀린 답"));
                })));
            }
            case "find" -> fields.add(Fields.integer("need", "찾을 횟수", 3, 1, 50));
            case "path" -> {
                fields.add(Fields.integer("width", "가로 발판 수", 5, 2, 15));
                fields.add(Fields.integer("length", "건너는 줄 수", 8, 2, 30));
            }
            default -> {
            }
        }
        return fields;
    }

    private static Field rounds() {
        Function<ConfigurationSection, String> text = now -> {
            List<Integer> rounds = now.contains("rounds") ? now.getIntegerList("rounds") : List.of(3, 4, 6);
            return String.join(", ", rounds.stream().map(String::valueOf).toList());
        };
        return Buttons.of(Material.REPEATER, "§b단계마다 외울 수", now -> List.of("§f" + text.apply(now), "§e클릭하고 채팅에 차례로 입력합니다. 예: 3 4 6"), now -> "§7단계: §f" + text.apply(now),
                (menu, player, click) -> menu.ask(player, "단계마다 외울 수를 차례로 입력하세요. 예: 3 4 6", answer -> {
                    if (!answer.trim().matches("\\d{1,2}([\\s,]+\\d{1,2})*")) throw new IllegalArgumentException("숫자를 띄어서 입력해 주세요. 예: 3 4 6");
                    List<Integer> rounds = Arrays.stream(answer.trim().split("[\\s,]+")).map(Integer::parseInt).toList();
                    menu.node().change(section -> section.set("rounds", rounds));
                }));
    }

    // ==========================================
    // 방
    // ==========================================

    private List<Field> roomFields(String id, ConfigurationSection now) {
        List<Field> fields = new ArrayList<>(List.of(
                Fields.text("name", "이름", null),
                Fields.areas("area", "맵에서 복사할 구역", "하나만 정합니다. 비워 두면 둥근 돌 방을 만듭니다.", "고친 맵을 다시 복사하려면 /던전관리 방갱신")));
        if (Buttons.areaWorld(now).isEmpty()) {
            fields.add(Fields.integer("radius", "둥근 방의 반지름", 22, 8, 60));
            return fields;
        }
        fields.add(Buttons.point("entrance", "들어오는 자리", "처음 들어왔을 때와 실패했을 때 서는 곳입니다."));
        fields.add(Buttons.point("center", "가운데 자리", "환영과 보스가 나오는 곳입니다."));
        fields.add(Buttons.of(Material.STONE_BUTTON, "§b기믹과 퍼즐의 자리", List.of("§7장치를 놓거나 서 있을 자리를 이름으로 묶습니다.", "§e클릭하면 엽니다."),
                (menu, player, click) -> new SpotsMenu(menu, menu.returnTo(player)).open(player)));
        return fields;
    }

    // ==========================================
    // config.yml
    // ==========================================

    List<Field> settings() {
        return List.of(
                Fields.integer("max-open", "동시에 열 수 있는 던전", 5, 1, 100, "가득 차면 순서를 기다립니다."),
                Fields.decimal("idle-seconds", "시작하지 않으면 닫기(초)", 600, 60, 0, 86_400),
                Fields.integer("away-seconds", "접속이 끊긴 자리(초)", 300, 0, 3600, "이 안에 돌아오면 이어서 합니다."),
                Fields.decimal("enter-seconds", "들어가기 전 시간(초)", 5, 1, 0, 60),
                Fields.decimal("gate-range", "입구에 모이는 거리", 30, 5, 1, 1000),
                Fields.page("summoner", "환영", Material.ARMOR_STAND, List.of(
                        Fields.text("name", "이름", "&b노른의 환영"),
                        Fields.choice("entity", "모습", EntityType.MANNEQUIN.name(), Kinds::entities),
                        Fields.decimal("seconds", "말을 건 뒤 시작까지(초)", 10, 1, 0, 120),
                        Fields.lines("lines", "대사")), "말을 걸면 싸움이 시작됩니다."),
                Fields.page("downed", "쓰러짐", Material.TOTEM_OF_UNDYING, List.of(
                        Fields.decimal("seconds", "관전으로 바뀌기까지(초)", 30, 5, 0, 600),
                        Fields.decimal("revive-seconds", "일으키는 시간(초)", 3, 0.5, 0.1, 60),
                        Fields.decimal("revive-range", "일으키는 거리", 2.5, 0.5, 0.5, 20),
                        Fields.decimal("health", "일어난 뒤 체력(%)", 30, 5, 1, 100))),
                Fields.page("gimmick", "기믹", Material.SHIELD, List.of(
                        Fields.decimal("stun-seconds", "해냈을 때 보스가 쓰러지는 시간(초)", 8, 1, 0, 120),
                        Fields.decimal("stun-damage", "그동안 더 받는 피해(%)", 25, 5, 0, 1000),
                        Fields.decimal("retry-seconds", "실패한 뒤 다시 나오기까지(초)", 20, 1, 0, 600),
                        Fields.integer("max-fails", "막힌 체력이 풀리는 실패 횟수", 3, 1, 100),
                        Fields.decimal("endure-seconds", "혼자 남았을 때 버티는 시간(초)", 20, 1, 1, 600),
                        Fields.integer("single-minus", "한 명씩 맡는 자리에서 빼는 수", 2, 0, 7, "자리 수 = 인원 - 이 값"))),
                health(),
                Fields.page("rewards", "보상", Material.CHEST, List.of(
                        Fields.integer("daily-limit", "하루에 받는 횟수", 5, 0, 1000, "보스마다 따로 셉니다."),
                        Fields.integer("reset-hour", "새날이 시작되는 시각", 5, 0, 23),
                        Fields.decimal("share", "상자를 받는 기준", 30, 5, 0, 100, "이 값 ÷ 인원 %를 넘어야 합니다.", "30이면 4명일 때 7.5%입니다."),
                        Fields.decimal("loot-seconds", "상자가 남아 있는 시간(초)", 120, 10, 0, 3600),
                        Fields.decimal("again-seconds", "다시 도전할 수 있을 때까지(초)", 15, 5, 0, 3600),
                        Fields.choice("announce-grade", "모두에게 알리는 등급", Grade.LEGENDARY.id(), () -> options(Grade.values(), Grade::id, Grade::id), "이 등급부터 빛기둥도 나옵니다."),
                        Fields.decimal("luck-chance", "행운 1마다 늘어나는 확률(%)", 0.5, 0.1, 0, 100))));
    }

    private static Field health() {
        Function<ConfigurationSection, String> text = now -> {
            List<Double> values = now.contains("health-by-players") ? now.getDoubleList("health-by-players") : List.of(1.0, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0);
            return String.join(", ", values.stream().map(Sections::number).toList());
        };
        return Buttons.of(Material.REDSTONE, "§b인원에 따른 체력 배율", now -> List.of("§f" + text.apply(now), "§71명부터 차례입니다. 그보다 많으면 마지막 값을 씁니다.", "§e클릭하고 채팅에 차례로 입력합니다."),
                now -> "§7인원 배율: §f" + text.apply(now), (menu, player, click) -> menu.ask(player, "1명부터 8명까지의 배율을 차례로 입력하세요. 예: 1 1 1.5 2 2.5 3 3.5 4", answer -> {
                    if (!answer.trim().matches("\\d+(\\.\\d+)?([\\s,]+\\d+(\\.\\d+)?)*")) throw new IllegalArgumentException("숫자를 띄어서 입력해 주세요.");
                    List<Double> values = Arrays.stream(answer.trim().split("[\\s,]+")).map(Double::parseDouble).toList();
                    menu.node().change(section -> section.set("health-by-players", values));
                }));
    }

    private static Map<String, String> entities() {
        return Arrays.stream(EntityType.values()).filter(type -> type != EntityType.PLAYER && type.getEntityClass() != null && LivingEntity.class.isAssignableFrom(type.getEntityClass()))
                .map(EntityType::name).sorted().collect(Collectors.toMap(Function.identity(), Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }
}
