package org.rpg.rpgCore.api;

import org.bukkit.inventory.ItemStack;

/** "rpgitem:이름"처럼 앞부분이 같은 아이템을 만드는 곳. */
public interface ItemSource {

    /** 아이템 1개를 만든다. 없는 이름이면 null. 옵션이 랜덤인 장비는 부를 때마다 새로 정한다. */
    ItemStack create(String name);

    /** 이 아이템이 그 이름의 아이템인지. 개수와 랜덤 옵션은 보지 않는다. */
    boolean matches(String name, ItemStack item);

    /** 이 아이템의 이름. 여기서 만든 아이템이 아니면 null. 게임 안에서 아이템을 고를 때 쓴다. */
    default String nameOf(ItemStack item) {
        return null;
    }
}
