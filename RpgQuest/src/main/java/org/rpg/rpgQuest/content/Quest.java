package org.rpg.rpgQuest.content;

import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;

import java.util.List;
import java.util.Set;

/**
 * 퀘스트.
 *
 * @param level     받을 수 있는 레벨
 * @param after     모두 끝내야 받을 수 있는 앞 퀘스트
 * @param auto      조건이 되면 저절로 시작하는지
 * @param giver     주는 인물. 저절로 시작하거나 창에서 받으면 null
 * @param finish    끝내는 방법
 * @param turnIn    끝내는 인물. 인물에게 끝내는 것이 아니면 null
 */
public record Quest(String id, String name, Kind kind, int level, List<String> after, boolean auto, String giver, Finish finish, String turnIn,
                    ConditionSet conditions, List<String> description, List<String> offer, List<String> progress, List<String> complete,
                    List<Objective> objectives, RewardSet rewards, List<String> rewardTexts) {

    /** 주는 인물이나 끝내는 인물 자리에 쓰는 말. 저절로, /퀘스트 창에서, 받은 곳과 같은 곳에서. */
    public static final String AUTO = "auto";
    public static final String MENU = "menu";
    public static final String SAME = "giver";
    /** 인물의 이름으로 쓸 수 없다. */
    static final Set<String> RESERVED = Set.of(AUTO, MENU, SAME);

    public enum Finish {
        NPC, MENU, AUTO
    }

    public enum Kind {
        /** 시간을 되돌리면 처음부터 다시 한다. 포기할 수 없다. */
        MAIN("main", "메인", "§6"),
        SIDE("side", "일반", "§a"),
        CLASS("class", "전직", "§d");

        private final String id;
        private final String displayName;
        private final String color;

        Kind(String id, String displayName, String color) {
            this.id = id;
            this.displayName = displayName;
            this.color = color;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        public String color() {
            return color;
        }

        static Kind find(String id) {
            for (Kind kind : values()) if (kind.id.equals(id)) return kind;
            throw new IllegalArgumentException("kind에는 main, side, class 중 하나를 씁니다: " + id);
        }
    }

    /** 보상을 받은 기록의 이름. 다른 모듈의 조건에서도 쓴다. */
    public String claimSource() {
        return "quest:" + id;
    }
}
