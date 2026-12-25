package org.rpg.rpgQuest.player;

import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 접속 중인 유저의 진행 상황. */
public final class Players {

    private static final String MODULE = "rpgquest";

    private final RpgCoreApi core;
    private final Map<UUID, Progress> loaded = new HashMap<>();

    public Players(RpgCoreApi core) {
        this.core = core;
    }

    public void join(Player player) {
        loaded.put(player.getUniqueId(), new Progress(core.getData(player, MODULE)));
    }

    public void quit(Player player) {
        loaded.remove(player.getUniqueId());
    }

    public boolean isLoaded(Player player) {
        return loaded.containsKey(player.getUniqueId());
    }

    public Progress get(Player player) {
        Progress progress = loaded.get(player.getUniqueId());
        if (progress == null) throw new IllegalStateException("진행 상황을 아직 불러오지 않은 유저입니다: " + player.getName());
        return progress;
    }

    /** 5초 안에 저장한다. */
    public void changed(Player player) {
        core.markChanged(player);
    }

    /** 지금 저장한다. 실패하면 RpgCore가 5초 뒤에 다시 저장한다. */
    public void saveNow(Player player) {
        core.saveThen(player, () -> { }, () -> { });
    }
}
