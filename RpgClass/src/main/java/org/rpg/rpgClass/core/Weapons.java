package org.rpg.rpgClass.core;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** RpgItem의 무기. */
public interface Weapons {

    /** RpgItem이 없을 때 쓴다. */
    Weapons NONE = new Weapons() {
        @Override
        public String type(ItemStack item) {
            return null;
        }

        @Override
        public boolean canFight(Player player, ItemStack item) {
            return false;
        }

        @Override
        public void bind(ItemStack item) {
        }

        @Override
        public String boundId(ItemStack item) {
            return null;
        }
    };

    /** 무기 종류. RpgItem 무기가 아니면 null. */
    String type(ItemStack item);

    /** 이 유저가 무기로 쓸 수 있는지. 레벨이 모자라면 false지만, 거래할 수 없게 묶은 무기는 다시 주지 않도록 언제나 true다. */
    boolean canFight(Player player, ItemStack item);

    /** 팔거나 버리거나 남에게 줄 수 없게 묶는다. */
    void bind(ItemStack item);

    /** 거래할 수 없게 묶은 무기를 RpgCore에서 부르는 이름. 묶이지 않았으면 null. */
    String boundId(ItemStack item);
}
