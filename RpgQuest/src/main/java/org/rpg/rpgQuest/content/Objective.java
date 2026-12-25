package org.rpg.rpgQuest.content;

import org.rpg.rpgCore.api.Condition;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** 퀘스트의 목표 하나. */
public sealed interface Objective {

    enum Type {
        KILL("kill", "몬스터 처치"), BOSS("boss", "보스 처치"), ITEM("item", "아이템 내기"),
        VISIT("visit", "장소 찾아가기"), TALK("talk", "인물과 대화"), CHECK("check", "조건 만족하기");

        private final String id;
        private final String displayName;

        Type(String id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        static Type find(String id) {
            for (Type type : values()) if (type.id.equals(id)) return type;
            throw new IllegalArgumentException("없는 목표입니다: " + id);
        }
    }

    /** 센 수를 저장할 때 쓰는 이름. 목표의 내용으로 만들어서, 순서를 바꿔도 센 수가 섞이지 않는다. */
    String key();

    default int amount() {
        return 1;
    }

    /** 화면에 보일 문구. 적지 않았으면 null. */
    String text();

    /** @param mobs 비어 있으면 아무 몬스터나 */
    record Kill(Set<String> mobs, int minLevel, boolean elite, int amount, String text) implements Objective {
        @Override
        public String key() {
            return "kill " + String.join(",", new TreeSet<>(mobs)) + (minLevel > 1 ? " " + minLevel : "") + (elite ? " elite" : "");
        }

        public boolean matches(String mob, int level, boolean isElite) {
            return (mobs.isEmpty() || mobs.contains(mob)) && level >= minLevel && (isElite || !elite);
        }
    }

    record Boss(String boss, int amount, String text) implements Objective {
        @Override
        public String key() {
            return "boss " + boss;
        }
    }

    /** 끝낼 때 낸다. 센 수를 저장하지 않고 인벤토리에서 바로 센다. */
    record Item(String item, int amount, String text) implements Objective {
        @Override
        public String key() {
            return "item " + item;
        }
    }

    record Visit(String place, String text) implements Objective {
        @Override
        public String key() {
            return "visit " + place;
        }
    }

    record Talk(String npc, List<String> lines, String text) implements Objective {
        @Override
        public String key() {
            return "talk " + npc;
        }
    }

    /** 한 번 만족하면 그 뒤에 달라져도 채운 것으로 둔다. */
    record Check(Condition condition, String source, String text) implements Objective {
        @Override
        public String key() {
            return "check " + source;
        }
    }
}
