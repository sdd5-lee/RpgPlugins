package org.rpg.rpgDungeon.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.settings.ElementType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.content.Step;
import org.rpg.rpgStat.api.DamageKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 보스의 공격, 스킬, 기믹을 고치는 칸. */
final class BossFields {

    private static final int MAX_LEVEL = 1000;

    private final Kinds kinds;

    BossFields(Kinds kinds) {
        this.kinds = kinds;
    }

    List<Field> fields(String id, ConfigurationSection now) {
        return List.of(
                Fields.text("name", "이름", null),
                Fields.choice("mob", "몬스터", null, kinds::mobs, "RpgMob의 몬스터입니다. 기본 체력과 방어력은 그쪽에서 정합니다."),
                Fields.integer("level", "레벨", 1, 1, MAX_LEVEL),
                Fields.decimal("health", "체력 배율", 1, 0.1, 0.01, 1000, "몬스터의 체력에 곱합니다.", "인원에 따른 배율은 기본 설정에 있습니다."),
                Fields.decimal("solo-health", "혼자일 때 체력 배율", 1, 0.1, 0.01, 1000, "혼자 싸울 때 보스와 부하의 체력에 한 번 더 곱합니다.", "여럿이 싸우는 보스는 0.5로 두면 한 사람이 깎을 체력이 같아집니다."),
                Fields.material("icon", "아이콘", Material.DRAGON_HEAD),
                kinds.look(),
                Fields.choice("debuff", "보스전 디버프", "", () -> Kinds.orNothing(kinds.buffs()), "싸우는 동안 걸립니다.", "boss-로 시작하는 것을 고릅니다."),
                Fields.page("attack", "공격", Material.IRON_SWORD, List.of(
                        Fields.decimal("every", "사이 시간(초)", 3, 0.5, 0.1, 120),
                        moves("moves", "공격 목록", "순서대로 하나씩 씁니다.")), "늘 쓰는 기본 공격"),
                Fields.page("skill", "스킬", Material.BLAZE_POWDER, List.of(
                        Buttons.range(Material.CLOCK, "every", "사이 시간", "초", 10, 15),
                        moves("moves", "스킬 목록", "아무거나 하나 씁니다.")), "가끔 쓰는 큰 공격"),
                Fields.list("gates", "기믹 목록", Material.SHIELD, gate(), "정한 체력에서 나옵니다. 해낼 때까지 체력이 더 내려가지 않습니다."),
                Fields.list("calls", "체력마다 한 번", Material.BELL, call(), "부하를 부를 때 씁니다."),
                Buttons.page(Material.BLAZE_ROD, "enrage", "발악", inside -> List.of(
                        Fields.integer("at", "시작하는 체력(%)", 15, 1, 99),
                        Fields.decimal("speed", "이동 속도 배율", 1.3, 0.1, 0.1, 5),
                        Fields.decimal("haste", "공격 사이 시간 배율", 0.7, 0.05, 0.1, 5, "작을수록 자주 공격합니다."),
                        moves("start", "시작할 때 쓰는 것"),
                        Fields.decimal("repeat", "다시 쓰는 간격(초)", 0, 1, 0, 600, "시작할 때 쓰는 것을 되풀이합니다. 0이면 한 번만 씁니다."),
                        moves("skill", "바뀐 스킬", "비워 두면 원래 스킬을 씁니다.")), "값을 하나라도 정하면 생깁니다."),
                Fields.page("rewards", "보상", Material.CHEST, List.of(
                        Fields.rewards("clear", "깬 사람 모두", "하루에 정한 횟수까지 받습니다."),
                        Fields.list("chest", "상자에 넣을 것", Material.CHEST, loot(), "기준을 넘은 사람만 받습니다."),
                        Fields.rewards("first", "첫 처치", "기준을 넘고 처음 깬 사람이 한 번만 받습니다."),
                        Fields.items("first-equipment", "첫 처치 장비", "이 중 하나를 확정으로 줍니다."))));
    }

    // ==========================================
    // 패턴
    // ==========================================

    private Field moves(String path, String name, String... help) {
        return Fields.list(path, name, Material.BLAZE_POWDER, new ElementType("패턴", Material.BLAZE_POWDER, move -> move.getString("name", "이름 없음"), move -> List.of(
                Fields.text("name", "이름", null, "맞은 사람에게 보입니다."),
                kinds.look(),
                Fields.list("steps", "동작 목록", Material.REPEATER, step(), "위에서부터 차례로 합니다."),
                embers()), BossFields::fillMove), help);
    }

    private static void fillMove(ConfigurationSection move) {
        move.set("name", "새 패턴");
        move.set("steps", List.of(Map.of("type", Step.Type.HIT.id())));
    }

    private static Field embers() {
        return Fields.integer("embers", "불씨로 막기", 0, 0, 100, "파티가 끈 불씨가 이만큼이면 쓰지 않습니다. 0이면 늘 씁니다.");
    }

    private ElementType call() {
        return new ElementType("패턴", Material.BELL, call -> call.getInt("at") + "%: " + call.getString("name", "이름 없음"), call -> List.of(
                Fields.integer("at", "체력(%)", 50, 1, 100),
                Fields.text("name", "이름", null),
                kinds.look(),
                Fields.list("steps", "동작 목록", Material.REPEATER, step()),
                embers()), draft -> {
            fillMove(draft);
            draft.set("at", 50);
        });
    }

    private ElementType step() {
        return new ElementType("동작", Material.REPEATER, this::stepTitle, this::stepFields, draft -> draft.set("type", Step.Type.HIT.id()));
    }

    private String stepTitle(ConfigurationSection step) {
        for (Step.Type type : Step.Type.values()) if (type.id().equals(step.getString("type"))) return type.displayName();
        return "§c종류를 골라 주세요";
    }

    private List<Field> stepFields(ConfigurationSection step) {
        List<Field> fields = new ArrayList<>(List.of(Fields.kind("type", "종류", null, () -> Kinds.options(Step.Type.values(), Step.Type::id, Step.Type::displayName))));
        switch (step.getString("type", "")) {
            case "hit" -> {
                String shape = step.getString("shape", "circle");
                fields.add(Fields.kind("shape", "모양", "circle", () -> Kinds.options(Step.Shape.values(), BossFields::idOf, Step.Shape::displayName)));
                fields.add(Fields.kind("at", "때리는 곳", "boss", () -> Kinds.options(Step.Aim.values(), BossFields::idOf, Step.Aim::displayName)));
                fields.add(Fields.decimal("range", shape.equals("circle") ? "반지름" : "길이", 4, 0.5, 0.5, 60));
                if (shape.equals("cone")) fields.add(Fields.decimal("angle", "각도", 90, 10, 10, 360));
                if (shape.equals("line")) fields.add(Fields.decimal("width", "너비", 3, 0.5, 0.5, 30));
                if (step.getString("at", "boss").equals("random")) fields.add(Fields.integer("count", "자리 수", 1, 1, 20));
                if (step.getString("at", "boss").equals("boss") && !shape.equals("circle")) fields.add(Fields.toggle("back", "뒤쪽을 때리기", false));
                addStrike(fields);
            }
            case "path" -> {
                fields.add(Fields.decimal("length", "길의 길이", 14, 1, 2, 60));
                fields.add(Fields.integer("points", "터지는 수", 5, 2, 20));
                fields.add(Fields.decimal("range", "하나의 반지름", 2.5, 0.5, 0.5, 60));
                fields.add(Fields.decimal("interval", "터지는 간격(초)", 0.3, 0.1, 0, 5));
                fields.add(Fields.toggle("hide", "땅속에 숨기", false, "가는 동안 보이지도 맞지도 않습니다."));
                addStrike(fields);
            }
            case "summon" -> fields.addAll(List.of(Fields.choice("mob", "몬스터", null, kinds::mobs), Fields.integer("count", "한 번에", 1, 1, 20),
                    Fields.integer("max", "최대", 8, 1, 50, "이만큼 살아 있으면 더 부르지 않습니다.")));
            case "husk" -> fields.addAll(List.of(Fields.choice("mob", "부술 물체", null, kinds::mobs, "움직이지 않는 몬스터로 나옵니다."),
                    Fields.decimal("stun", "멈추는 시간(초)", 5, 0.5, 0, 60, "부수면 보스가 이만큼 쓰러집니다.")));
            case "buff" -> {
                fields.add(Fields.choice("to", "누구에게", "self", () -> Fields.options("self", "보스", "players", "모든 유저")));
                fields.add(Fields.choice("effect", "거는 효과", null, kinds::buffs));
                addEffectValues(fields);
            }
            default -> {
            }
        }
        return fields;
    }

    private void addStrike(List<Field> fields) {
        fields.add(Fields.decimal("warn", "예고 시간(초)", 1, 0.1, 0, 10));
        fields.add(Fields.decimal("percent", "피해(최대 체력의 %)", 15, 1, 0, 500, "방어력으로 줄어듭니다."));
        fields.add(Fields.choice("kind", "피해 종류", DamageKind.PHYSICAL.id(), () -> Fields.options("physical", "물리", "magic", "마법")));
        fields.add(Fields.choice("buff", "거는 효과", "", () -> Kinds.orNothing(kinds.buffs())));
        addEffectValues(fields);
        fields.add(Buttons.page(Material.LILY_PAD, "pool", "남는 장판", pool -> List.of(
                Fields.decimal("seconds", "시간(초)", 5, 0.5, 0, 120),
                Fields.decimal("percent", "1초마다 피해(%)", 4, 0.5, 0, 100)), "때린 자리에 남습니다. 값을 하나라도 정하면 생깁니다."));
    }

    private static void addEffectValues(List<Field> fields) {
        fields.add(Fields.integer("tier", "효과의 단계", 1, 1, 3));
        fields.add(Fields.decimal("time", "효과의 시간(초)", 0, 0.5, 0, 600, "0이면 그 효과의 기본 시간입니다."));
    }

    private static String idOf(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    // ==========================================
    // 기믹
    // ==========================================

    private ElementType gate() {
        return new ElementType("기믹", Material.SHIELD, gate -> gate.getInt("at") + "%: " + gate.getString("name", "이름 없음"), this::gateFields, draft -> {
            draft.set("at", 70);
            draft.set("type", Gimmick.Type.STAND.id());
            draft.set("name", "새 기믹");
        });
    }

    private List<Field> gateFields(ConfigurationSection gate) {
        String type = gate.getString("type", "");
        List<Field> fields = new ArrayList<>(List.of(
                Fields.integer("at", "나오는 체력(%)", 50, 1, 99),
                Fields.kind("type", "종류", null, () -> Kinds.options(Gimmick.Type.values(), Gimmick.Type::id, Gimmick.Type::displayName)),
                Fields.text("name", "이름", null),
                kinds.look(),
                Fields.text("text", "하는 방법", "", "비워 두면 종류에 맞는 설명이 나옵니다."),
                Fields.decimal("warn", "예고 시간(초)", 2, 0.5, 0, 30),
                Fields.decimal("seconds", "제한 시간(초)", 25, 1, 0.1, 600),
                Fields.decimal("percent", "실패했을 때 피해(%)", 30, 5, 0, 500)));
        boolean seats = List.of("stand", "press", "carry").contains(type);
        if (seats) fields.add(Fields.integer("each", "한 자리에 필요한 사람", 1, 1, 8, "1이면 자리 수가 인원 - 2, 2 이상이면 인원 ÷ 이 값입니다."));
        switch (type) {
            case "stand" -> fields.addAll(List.of(hold("서 있는 시간(초)"), range("자리의 반지름")));
            case "press" -> fields.addAll(List.of(Fields.decimal("within", "모두 누를 시간(초)", 2, 0.5, 0.1, 60, "처음 누른 때부터 셉니다."), block("장치의 블록")));
            case "lure" -> fields.add(range("자리의 반지름"));
            case "carry" -> fields.addAll(List.of(range("내려놓는 자리의 반지름"), block("물건의 블록"), Fields.text("to", "내려놓는 자리의 이름", "", "비워 두면 보스의 발밑입니다.")));
            case "order" -> fields.addAll(List.of(Fields.integer("count", "장치 수", 3, 1, 20), block("장치의 블록")));
            case "rescue" -> fields.addAll(List.of(Fields.integer("per", "몇 명마다 한 명", 4, 1, 8, "4면 4~7명에 1명, 8명에 2명을 붙잡습니다."), hold("웅크리는 시간(초)"), range("닿는 거리")));
            default -> {
            }
        }
        if (!type.equals("rescue")) {
            fields.add(Fields.text("spots", "자리의 이름", "", "방에서 정한 자리의 이름입니다.", "비워 두면 가운데 둘레에 놓습니다."));
            fields.add(Fields.decimal("distance", "가운데에서의 거리", 7, 0.5, 1, 60, "자리를 정하지 않았을 때 씁니다."));
        }
        boolean still = List.of("stand", "press", "order", "rescue").contains(type);
        fields.add(Fields.toggle("still", "보스가 멈춰 있기", still));
        fields.add(Fields.toggle("guard", "보스가 피해를 받지 않기", gate.getBoolean("still", still)));
        fields.add(embers());
        return fields;
    }

    private static Field hold(String name) {
        return Fields.decimal("hold", name, 3, 0.5, 0, 60);
    }

    private static Field range(String name) {
        return Fields.decimal("range", name, 1.8, 0.1, 0.5, 30);
    }

    private static Field block(String name) {
        return Buttons.block("block", name, "비워 두면 맵에 있는 블록을 그대로 씁니다.");
    }

    // ==========================================
    // 상자
    // ==========================================

    private ElementType loot() {
        return new ElementType("아이템", Material.GOLD_INGOT, loot -> {
            List<String> items = loot.getStringList("items");
            String item = loot.getString("item", "");
            return (item.isEmpty() ? items.isEmpty() ? "§c골라 주세요" : items.getFirst() : item) + (items.size() > 1 ? " 외" : "") + " §7" + Sections.number(loot.getDouble("chance", 100)) + "%";
        }, loot -> List.of(
                Fields.item("item", "아이템", ""),
                Fields.items("items", "여러 개 중 하나", "고른 것 중 하나가 나옵니다. 하나만 넣을 때는 위를 씁니다."),
                Fields.decimal("chance", "확률(%)", 100, 1, 0, 100),
                Buttons.range(Material.CHEST, "amount", "개수", "개", 1, 1),
                Fields.toggle("luck", "행운으로 확률 오르기", false)), draft -> draft.set("item", "minecraft:gold_ingot"));
    }
}
