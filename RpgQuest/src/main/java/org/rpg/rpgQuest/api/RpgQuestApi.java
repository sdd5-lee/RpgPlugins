package org.rpg.rpgQuest.api;

import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Set;

/**
 * 다른 플러그인이 쓰는 창구. {@code Bukkit.getServicesManager().load(RpgQuestApi.class)}로 얻는다.
 * 모든 메서드는 메인 스레드에서, 접속 중인 유저에게만 부른다.
 */
public interface RpgQuestApi {

    // ---- 던전이 알려 주는 것 ----

    /**
     * 보스를 잡았다고 알린다. 잡은 사람마다, 잡을 때마다 부른다. 퀘스트와 도감에 쓴다.
     * 첫 처치 보상은 주지 않으므로 부르는 쪽이 RpgCore의 claimOnce로 준다.
     *
     * @param boss 도감 파일의 open에 적은 보스 이름. 예: "lindwurm"
     */
    void bossKilled(Player player, String boss);

    /**
     * 불씨를 껐다고 기록하고, 처음이면 보상을 준다.
     *
     * @return 이미 끈 불씨면 false
     * @throws IllegalArgumentException 불씨가 없는 세계면
     */
    boolean extinguishEmber(Player player, String world);

    /** 이 유저가 끈 불씨의 세계 이름. */
    Set<String> getEmbers(Player player);

    /** 함께 끈 불씨의 종류 수. 여러 사람이 같은 불씨를 껐으면 한 번만 센다. */
    int countEmbers(Collection<? extends Player> players);

    /** 불씨가 있는 세계의 수. */
    int getEmberTotal();

    /**
     * 마지막 보스를 쓰러뜨린 파티의 결말을 정하고 기록한다. 불씨가 모자라면 모두의 메인 퀘스트, 불씨, 종족이 처음으로 돌아간다.
     *
     * @param players 접속해 있는 파티원 모두
     */
    Ending finishRagnarok(Collection<? extends Player> players);

    // ---- 조회 ----

    boolean isQuestDone(Player player, String quest);

    boolean isWorldOpen(Player player, String world);

    /** 고르지 않았으면 null. */
    String getFaction(Player player);
}
