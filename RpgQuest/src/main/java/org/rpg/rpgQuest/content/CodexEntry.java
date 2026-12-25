package org.rpg.rpgQuest.content;

import org.bukkit.Material;
import org.rpg.rpgCore.api.ConditionSet;

import java.util.List;

/**
 * 도감 항목 하나.
 *
 * @param trigger    여는 일
 * @param target     잡거나 만나거나 찾아갈 것의 이름. 조건만으로 열리면 null
 * @param conditions 그 일을 할 때 함께 만족해야 하는 조건
 * @param cluePlace  도착하면 단서가 열리는 장소. 없으면 null
 * @param clue       없으면 null
 * @param hidden     열거나 단서를 얻기 전까지 보이지 않고, 채운 정도를 셀 때 빠지는지
 */
public record CodexEntry(String id, String group, Kind kind, String name, Material icon, Trigger trigger, String target,
                         ConditionSet conditions, String cluePlace, String clue, boolean hidden, List<String> text) {

    public enum Kind {
        MONSTER("monster", "몬스터", Material.BONE, Trigger.MOB),
        BOSS("boss", "보스", Material.WITHER_SKELETON_SKULL, Trigger.BOSS),
        STORY("story", "이야기", Material.WRITTEN_BOOK, Trigger.CONDITION);

        private final String id;
        private final String displayName;
        private final Material icon;
        private final Trigger trigger;

        Kind(String id, String displayName, Material icon, Trigger trigger) {
            this.id = id;
            this.displayName = displayName;
            this.icon = icon;
            this.trigger = trigger;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        /** 아이콘을 적지 않았을 때. */
        public Material icon() {
            return icon;
        }

        /** 여는 방법을 적지 않았을 때. */
        public Trigger trigger() {
            return trigger;
        }

        static Kind find(String id) {
            for (Kind kind : values()) if (kind.id.equals(id)) return kind;
            throw new IllegalArgumentException("kind에는 monster, boss, story 중 하나를 씁니다: " + id);
        }
    }

    public enum Trigger {
        MOB("mob", "몬스터 처치"), BOSS("boss", "보스 처치"), PLACE("place", "장소 발견"), NPC("npc", "인물과 대화"),
        CONDITION("condition", "조건만 만족하면");

        private final String id;
        private final String displayName;

        Trigger(String id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        static Trigger find(String id) {
            for (Trigger trigger : values()) if (trigger.id.equals(id)) return trigger;
            throw new IllegalArgumentException("open에는 mob, boss, place, npc, condition 중 하나를 씁니다: " + id);
        }
    }
}
