package org.rpg.rpgTrigger.content;

import org.rpg.rpgCore.api.ConditionSet;

import java.util.List;

/**
 * 트리거의 종류와 상관없이 같은 것.
 *
 * @param actions  위에서부터 차례로 할 일
 * @param cooldown 유저마다 다시 쓸 수 있을 때까지의 시간(초)
 * @param once     유저마다 한 번만
 * @param denied   조건이 맞지 않을 때의 안내. 비어 있으면 알리지 않는다
 * @param needed   명령어 뒤에 꼭 적어야 하는 값의 수
 */
public record Trigger(Kind kind, String id, List<Action> actions, ConditionSet conditions, int cooldown, boolean once, String denied, int needed) {

    /** 한 번만 주는 기록의 이름. "보상을 받은 적 있음" 조건에도 쓸 수 있다. */
    public String source() {
        return "trigger:" + kind.key() + ":" + id;
    }
}
