package org.rpg.rpgQuest.content;

import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;

import java.util.List;

/**
 * 대화할 수 있는 인물.
 *
 * @param talks    퀘스트가 없을 때의 대화. 위에서부터 조건이 맞는 첫 대화를 쓴다
 * @param visible  만족하는 유저에게만 보인다. 늘 보이면 null
 * @param warps    대화가 끝나면 보내 줄 곳. 하나면 바로 보내고, 여럿이면 목록에서 고르게 한다
 * @param actions  대화가 끝나면 하는 일. 이동보다 먼저 한다
 * @param cooldown actions를 다시 할 수 있을 때까지의 시간(초)
 * @param at       서 있는 곳. 세우지 않았으면 null
 * @param skin     모습을 빌릴 마인크래프트 계정의 이름. 기본 모습이면 null
 */
public record Npc(String id, String name, List<Talk> talks, ConditionSet visible, List<Warp> warps, RewardSet actions, int cooldown,
                  Spot at, String skin) {

    /** @param actions 대화가 끝날 때마다 하는 일 */
    public record Talk(ConditionSet conditions, List<String> lines, RewardSet actions) {
    }
}
