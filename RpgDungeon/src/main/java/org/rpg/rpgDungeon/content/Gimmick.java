package org.rpg.rpgDungeon.content;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/**
 * 체력이 정한 만큼 줄면 나오는 기믹. 종류마다 쓰는 값이 다르다.
 *
 * @param text     하는 방법
 * @param look     이펙트의 이름
 * @param embers   파티가 끈 불씨가 이만큼이면 건너뛴다. 0이면 늘 나온다
 * @param warn     시작하기 전에 자리를 보여 주는 시간(틱)
 * @param time     제한 시간(틱)
 * @param percent  실패했을 때의 피해. 최대 체력의 %
 * @param still    하는 동안 보스가 멈춰 있는지
 * @param guard    하는 동안 보스가 피해를 받지 않는지
 * @param spots    방에 정해 둔 자리의 이름. 없으면 null이고, 가운데에서 distance만큼 떨어진 원 위에 놓는다
 * @param each     한 자리에 필요한 사람 수
 * @param per      구하기에서 몇 명마다 한 명을 붙잡는지
 * @param count    순서 맞추기의 장치 수
 * @param hold     서 있거나 웅크려야 하는 시간(틱)
 * @param within   동시에 누르기에서 처음부터 마지막까지의 시간(틱)
 * @param range    자리의 반지름
 * @param block    장치나 물건의 모양. 순서 맞추기와 동시에 누르기에서 null이면 맵에 있는 블록을 그대로 쓴다
 * @param to       나르기에서 갖다 놓을 자리의 이름. null이면 보스의 발밑
 */
public record Gimmick(Type type, String name, String text, String look, int embers, int warn, int time, double percent, boolean still, boolean guard,
                      String spots, double distance, int each, int per, int count, int hold, int within, double range, Material block, String to) {

    public enum Type {
        STAND("나눠 서기", true, "빛나는 자리에 나눠 서서 버티세요"),
        PRESS("동시에 누르기", true, "빛나는 장치를 함께 누르세요"),
        LURE("유인하기", false, "보스를 빛나는 자리로 끌고 가세요"),
        CARRY("나르기", false, "빛나는 물건을 날라 주세요. 든 사람은 공격할 수 없습니다"),
        ORDER("순서 맞추기", true, "장치가 빛난 순서대로 누르세요"),
        RESCUE("구하기", true, "붙잡힌 동료 옆에서 웅크려 풀어 주세요");

        private final String displayName;
        private final boolean still;
        private final String help;

        Type(String displayName, boolean still, String help) {
            this.displayName = displayName;
            this.still = still;
            this.help = help;
        }

        public String displayName() {
            return displayName;
        }

        /** 적지 않았을 때 보스가 멈춰 있는지. */
        public boolean still() {
            return still;
        }

        public String help() {
            return help;
        }

        public String id() {
            return Step.idOf(this);
        }
    }

    static Gimmick read(ConfigurationSection section) {
        Type type = Step.find(Type.class, section.getString("type", ""), "기믹");
        String text = Yaml.optional(section, "text");
        boolean still = section.getBoolean("still", type.still());
        return new Gimmick(type, Yaml.text(section, "name"), text == null ? type.help() : Yaml.color(text), Yaml.look(section), Yaml.whole(section, "embers", 0, 0, 100),
                Yaml.ticks(section, "warn", 2, 30), Math.max(1, Yaml.ticks(section, "seconds", 25, 600)), Yaml.number(section, "percent", 30, 0, 500),
                still, section.getBoolean("guard", still), Yaml.optional(section, "spots"), Yaml.number(section, "distance", 7, 1, 60),
                Yaml.whole(section, "each", 1, 1, 8), Yaml.whole(section, "per", 4, 1, 8), Yaml.whole(section, "count", 3, 1, 20),
                Yaml.ticks(section, "hold", 3, 60), Math.max(1, Yaml.ticks(section, "within", 2, 60)), Yaml.number(section, "range", 1.8, 0.5, 30),
                Yaml.block(section, "block", null), Yaml.optional(section, "to"));
    }
}
