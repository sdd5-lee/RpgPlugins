package org.rpg.rpgMob.api;

import org.bukkit.Color;

/** 바닥에 칠한 자리. 만든 쪽이 치워야 한다. 서버를 다시 켜면 남지 않는다. */
public interface FloorMark {

    void setColor(Color color);

    /** 때리는 순간 밝게 번쩍이고 사라진다. */
    void flash();

    void remove();
}
