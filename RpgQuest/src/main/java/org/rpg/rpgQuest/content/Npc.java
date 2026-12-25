package org.rpg.rpgQuest.content;

import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;

import java.util.List;

/**
 * 대화할 수 있는 인물.
 *
 * @param talks   퀘스트가 없을 때의 대화. 위에서부터 조건이 맞는 첫 대화를 쓴다
 * @param visible 만족하는 유저에게만 보인다. 늘 보이면 null
 */
public record Npc(String id, String name, List<Talk> talks, ConditionSet visible) {

    /** @param actions 대화가 끝날 때마다 하는 일 */
    public record Talk(ConditionSet conditions, List<String> lines, RewardSet actions) {
    }
}
