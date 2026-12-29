package org.rpg.rpgDungeon.content;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 보스 하나의 싸우는 방법과 보상. 체력과 스탯은 RpgMob에, 모습은 MythicMobs에 있다.
 *
 * @param id          퀘스트와 도감이 쓰는 이름
 * @param mob         RpgMob의 몬스터
 * @param look        나타날 때, 발악할 때, 쓰러졌을 때의 이펙트
 * @param health      체력에 더 곱하는 값
 * @param soloHealth  혼자 싸울 때 보스와 부하의 체력에 한 번 더 곱하는 값
 * @param debuff      싸우는 동안 유저에게 거는 RpgStat의 보스전 디버프. 없으면 null
 * @param attackEvery 공격 사이의 시간(틱)
 * @param skillMin    스킬 사이의 가장 짧은 시간(틱)
 * @param skillMax    스킬 사이의 가장 긴 시간(틱)
 * @param gates       체력이 많은 것부터
 * @param enrage      발악. 없으면 null
 */
public record Boss(String id, String name, Material icon, String mob, String look, int level, double health, double soloHealth, String debuff, int debuffTier,
                   int attackEvery, List<Move> attacks, int skillMin, int skillMax, List<Move> skills, List<Gate> gates, List<Call> calls, Enrage enrage,
                   Rewards rewards) {

    /** 체력이 {@code at}%가 되면 나오는 기믹. */
    public record Gate(int at, Gimmick gimmick) {
    }

    /** 체력이 {@code at}%가 되면 한 번 쓰는 패턴. */
    public record Call(int at, Move move) {
    }

    /**
     * @param speed  이동 속도에 곱하는 값
     * @param haste  공격과 스킬 사이의 시간에 곱하는 값
     * @param start  시작할 때 쓰는 패턴
     * @param repeat start를 다시 쓰는 간격(틱). 0이면 한 번만
     * @param skills 비어 있으면 원래 스킬을 그대로 쓴다
     */
    public record Enrage(int at, double speed, double haste, List<Move> start, int repeat, List<Move> skills) {
    }

    /**
     * @param clear          깬 사람 모두. 하루 횟수에 들어간다
     * @param chest          기준을 넘은 사람의 상자
     * @param first          기준을 넘고 처음 깬 사람. 한 번만
     * @param firstEquipment 처음 깬 사람에게 이 중 하나를 확정으로 준다
     */
    public record Rewards(RewardSet clear, List<Loot> chest, RewardSet first, List<String> firstEquipment) {
        public boolean isEmpty() {
            return clear.rewards().isEmpty() && chest.isEmpty() && first.rewards().isEmpty() && firstEquipment.isEmpty();
        }
    }

    /** 레벨을 붙인 이름. 예: Lv.30 린드부름 */
    public String fullName() {
        return "Lv." + level + " " + name;
    }

    public List<Move> moves() {
        List<Move> result = new ArrayList<>(attacks);
        result.addAll(skills);
        calls.forEach(call -> result.add(call.move()));
        if (enrage != null) {
            result.addAll(enrage.start());
            result.addAll(enrage.skills());
        }
        return result;
    }

    /** 이 보스와 보스가 부르는 몬스터. */
    public Set<String> mobs() {
        Set<String> result = new LinkedHashSet<>(Set.of(mob));
        for (Move move : moves()) {
            for (Step step : move.steps()) {
                if (step instanceof Step.Summon summon) result.add(summon.mob());
                if (step instanceof Step.Husk husk) result.add(husk.mob());
            }
        }
        return result;
    }

    /** 쓰는 이펙트의 이름. */
    public Set<String> looks() {
        Set<String> result = new LinkedHashSet<>(Set.of(look));
        moves().forEach(move -> result.add(move.look()));
        gates.forEach(gate -> result.add(gate.gimmick().look()));
        return result;
    }

    /** 쓰는 RpgStat의 효과. */
    Set<String> buffs() {
        Set<String> result = new LinkedHashSet<>();
        if (debuff != null) result.add(debuff);
        for (Move move : moves()) {
            for (Step step : move.steps()) {
                Step.Effect effect = switch (step) {
                    case Step.Hit hit -> hit.strike().effect();
                    case Step.Path path -> path.strike().effect();
                    case Step.Buff buff -> buff.effect();
                    default -> null;
                };
                if (effect != null) result.add(effect.buff());
            }
        }
        return result;
    }

    static Boss read(String id, ConfigurationSection section, RpgCoreApi core) {
        ConfigurationSection attack = Sections.copy(section.getConfigurationSection("attack"));
        ConfigurationSection skill = Sections.copy(section.getConfigurationSection("skill"));
        int[] every = Yaml.range(skill, "every", 10, 15, 1, 600);
        List<Gate> gates = Yaml.list(section, "gates", gate -> new Gate(Yaml.whole(gate, "at", 50, 1, 99), Gimmick.read(gate)));
        List<Call> calls = Yaml.list(section, "calls", call -> new Call(Yaml.whole(call, "at", 50, 1, 100), Move.read(call)));
        ConfigurationSection rage = section.getConfigurationSection("enrage");
        return new Boss(id, Yaml.text(section, "name"), Yaml.material(section, "icon", Material.DRAGON_HEAD), Yaml.text(section, "mob"), Yaml.look(section),
                Yaml.whole(section, "level", 1, 1, 1000), Yaml.number(section, "health", 1, 0.01, 1000), Yaml.number(section, "solo-health", 1, 0.01, 1000),
                Yaml.optional(section, "debuff"), Yaml.whole(section, "debuff-tier", 1, 1, 3),
                Math.max(1, Yaml.ticks(attack, "every", 3, 120)), Yaml.list(attack, "moves", Move::read),
                every[0] * Yaml.SECOND, every[1] * Yaml.SECOND, Yaml.list(skill, "moves", Move::read),
                gates.stream().sorted(Comparator.comparingInt(Gate::at).reversed()).toList(), calls, rage == null ? null : readEnrage(rage),
                readRewards(Sections.copy(section.getConfigurationSection("rewards")), core));
    }

    private static Enrage readEnrage(ConfigurationSection section) {
        return new Enrage(Yaml.whole(section, "at", 15, 1, 99), Yaml.number(section, "speed", 1.3, 0.1, 5), Yaml.number(section, "haste", 0.7, 0.1, 5),
                Yaml.list(section, "start", Move::read), Yaml.ticks(section, "repeat", 0, 600), Yaml.list(section, "skill", Move::read));
    }

    private static Rewards readRewards(ConfigurationSection section, RpgCoreApi core) {
        RewardSet clear = Yaml.rewards(core, section.getList("clear"));
        if (clear.needsSource()) throw new IllegalArgumentException("깰 때마다 주는 보상에는 스탯 포인트처럼 한 번만 받는 보상을 넣을 수 없습니다. 첫 클리어 보상에 넣어 주세요");
        List<String> equipment = List.copyOf(section.getStringList("first-equipment"));
        equipment.forEach(item -> core.createItems(item, 1)); // 없는 아이템이면 여기서 거절한다
        return new Rewards(clear, Yaml.list(section, "chest", loot -> Loot.read(loot, core)), Yaml.rewards(core, section.getList("first")), equipment);
    }
}
