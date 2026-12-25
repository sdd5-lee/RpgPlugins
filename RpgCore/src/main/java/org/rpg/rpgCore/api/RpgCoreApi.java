package org.rpg.rpgCore.api;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * 다른 모듈이 함께 쓰는 기능. ServicesManager에서 얻고, 모든 메서드는 메인 스레드에서 부른다.
 * 조건, 보상, 아이템은 {@code onEnable}에서 등록하고, 설정 파일은 서버가 다 켜진 다음 틱에 읽는다.
 */
public interface RpgCoreApi {

    // ---- 유저 데이터 ----

    /**
     * 모듈이 유저마다 쓰는 저장 공간. 숫자, 글자, 목록 같은 단순한 값만 넣는다.
     * 바꾼 뒤에는 {@link #markChanged}나 {@link #saveThen}을 부른다.
     */
    ConfigurationSection getData(Player player, String module);

    /** 5초 안에 저장한다. */
    void markChanged(Player player);

    /**
     * 지금 저장하고, 끝나면 메인 스레드에서 이어서 한다. 되돌릴 수 없는 보상을 주기 전에 쓴다.
     * 그사이 유저가 나가거나 서버가 꺼지면 나가기 직전에 끝낸다.
     *
     * @param onFailed 저장하지 못했을 때 할 일. 바꾼 값을 되돌린다
     */
    void saveThen(Player player, Runnable onSaved, Runnable onFailed);

    // ---- 조건 ----

    void registerCondition(String type, Function<Entry, Condition> factory);

    /**
     * 설정 파일의 조건 목록을 읽는다.
     *
     * @throws IllegalArgumentException 하나라도 잘못되면. 조건이 빠진 채로 통과시키지 않기 위해 전부 거절한다
     */
    ConditionSet parseConditions(List<?> raw);

    // ---- 보상 ----

    void registerReward(String type, Function<Entry, Reward> factory);

    /** @throws IllegalArgumentException 하나라도 잘못되면 */
    RewardSet parseRewards(List<?> raw);

    /**
     * 출처마다 한 번만 보상을 준다. 받았다는 기록을 먼저 저장하고, 저장에 성공했을 때만 준다.
     *
     * @param source 겹치지 않는 이름. 예: "boss:fenrir:first"
     * @param origin 보관함에 보여 줄 받은 곳. 예: "펜리르 첫 처치"
     */
    ClaimResult claimOnce(Player player, String source, String origin, RewardSet rewards);

    boolean hasClaimed(Player player, String source);

    /**
     * 횟수 제한 없이 준다.
     *
     * @throws IllegalArgumentException 출처가 있어야 하는 보상이 들어 있으면
     */
    void giveRewards(Player player, RewardSet rewards, String origin);

    // ---- 아이템 ----

    /** @param namespace 아이템 이름의 앞부분. "rpgitem"으로 등록하면 "rpgitem:이름"을 맡는다 */
    void registerItems(String namespace, ItemSource source);

    /**
     * 아이템을 만든다. 최대 개수를 넘으면 여러 묶음이 된다.
     *
     * @throws IllegalArgumentException 없는 아이템이면
     */
    List<ItemStack> createItems(String id, int amount);

    /** 인벤토리에 있는 개수. */
    int countItems(Player player, String id);

    /** 인벤토리에 넣고, 들어가지 않은 만큼 보관함에 넣는다. 받은 아이템은 바꾸지 않는다. */
    void giveItems(Player player, Collection<ItemStack> items, String origin);

    /** 바로 보관함에 넣는다. 접속하지 않은 유저도 된다. */
    void storeItems(UUID player, Collection<ItemStack> items, String origin);

    // ---- 전투 ----

    /** 정해진 시간 안에 때리거나 맞았으면 true. */
    boolean isInCombat(Player player);

    /** 전투가 풀릴 때까지 남은 시간(초). 전투 중이 아니면 0. */
    int combatSecondsLeft(Player player);

    // ---- 안내 ----

    /** 같은 문구는 3초에 한 번만 보낸다. */
    void sendNotice(Player player, String message);
}
