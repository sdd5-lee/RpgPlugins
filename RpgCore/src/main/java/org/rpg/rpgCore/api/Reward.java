package org.rpg.rpgCore.api;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 보상 하나. */
public interface Reward {

    /**
     * 메인 스레드에서 부른다. 줄 수 없으면 예외를 던진다. 나머지 보상은 그대로 주고 로그에 남는다.
     */
    void give(Player player, Context context);

    /** 출처가 있어야만 줄 수 있으면 true. 이런 보상은 한 묶음에 종류마다 하나만 넣을 수 있다. */
    default boolean needsSource() {
        return false;
    }

    interface Context {

        /** 한 번만 주는 보상의 출처. 횟수 제한 없이 주는 것이면 null. */
        String source();

        /** 줄 아이템을 모은다. 인벤토리에 들어가지 않으면 보관함으로 간다. */
        void addItem(ItemStack item);
    }
}
