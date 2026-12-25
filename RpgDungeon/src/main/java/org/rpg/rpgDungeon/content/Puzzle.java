package org.rpg.rpgDungeon.content;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/**
 * 불씨를 끄는 퍼즐. 종류마다 쓰는 값이 다르다.
 *
 * @param spots     방에 정해 둔 자리의 이름. 없으면 null이고 가운데 둘레에 놓는다
 * @param block     장치의 모양. null이면 맵에 있는 블록을 그대로 쓴다
 * @param count     자리를 정하지 않았을 때의 장치 수
 * @param rounds    순서대로 누르기: 단계마다 외울 개수
 * @param percent   틀렸을 때의 피해. 최대 체력의 %
 * @param need      문제 맞히기: 이어서 맞혀야 하는 수
 * @param width     발판 기억: 가로로 놓인 발판 수
 * @param length    발판 기억: 건너야 하는 줄 수
 */
public record Puzzle(Type type, String text, String spots, double distance, Material block, int count, List<Integer> rounds, double percent, int need,
                     int width, int length, List<Question> questions) {

    /** 첫 답이 맞는 답이다. 보여 줄 때 섞는다. */
    public record Question(String ask, List<String> answers) {
        static Question read(ConfigurationSection section) {
            List<String> answers = Yaml.lines(section, "answers");
            if (answers.size() < 2 || answers.size() > 7) throw new IllegalArgumentException("문제의 답은 2개부터 7개까지 적습니다. 첫 번째가 맞는 답입니다");
            return new Question(Yaml.text(section, "ask"), answers);
        }
    }

    public enum Type {
        ORDER("순서대로 누르기", "빛난 순서대로 누르세요"),
        TURN("돌려 맞추기", "장치를 돌려 끝까지 이으세요. 하나를 돌리면 다음 것도 함께 돌아갑니다"),
        QUIZ("문제 맞히기", "가운데를 눌러 문제에 답하세요"),
        FIND("진짜 찾기", "가까이 가면 따뜻한 것이 진짜입니다"),
        PATH("발판 기억하기", "빛난 발판만 밟고 건너세요");

        private final String displayName;
        private final String help;

        Type(String displayName, String help) {
            this.displayName = displayName;
            this.help = help;
        }

        public String displayName() {
            return displayName;
        }

        public String help() {
            return help;
        }

        public String id() {
            return Step.idOf(this);
        }
    }

    /** 아직 쓸 수 없는 이유. 쓸 수 있으면 null. */
    String problem() {
        return type == Type.QUIZ && questions.size() < need ? "문제가 " + need + "개 이상 있어야 합니다 (지금 " + questions.size() + "개)" : null;
    }

    static Puzzle read(ConfigurationSection section) {
        Type type = Step.find(Type.class, section.getString("type", ""), "퍼즐");
        String text = Yaml.optional(section, "text");
        List<Integer> rounds = section.contains("rounds") ? List.copyOf(section.getIntegerList("rounds")) : List.of(3, 4, 6);
        if (rounds.isEmpty() || rounds.stream().anyMatch(size -> size < 1 || size > 20)) throw new IllegalArgumentException("rounds에는 단계마다 외울 개수를 1부터 20까지 적습니다");
        List<Question> questions = Yaml.list(section, "questions", Question::read);
        int need = Yaml.whole(section, "need", 3, 1, 50);
        return new Puzzle(type, text == null ? type.help() : Yaml.color(text), Yaml.optional(section, "spots"), Yaml.number(section, "distance", 9, 2, 60),
                Yaml.block(section, "block", null), Yaml.whole(section, "count", 6, 2, 20), rounds, Yaml.number(section, "percent", 10, 0, 100), need,
                Yaml.whole(section, "width", 5, 2, 15), Yaml.whole(section, "length", 8, 2, 30), questions);
    }
}
