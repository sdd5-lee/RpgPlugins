package org.Economy.economyShop.shop;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 이름표로 구분하는 아이템. 이름이 같으면 랜덤 옵션이나 설명이 달라도 같은 상품이다. */
public interface NamedItems {

    /** RpgCore가 없을 때 쓴다. 상품을 모두 등록한 그대로의 아이템으로 사고판다. */
    NamedItems NONE = new NamedItems() {
        @Override
        public String idOf(ItemStack item) {
            return null;
        }

        @Override
        public ItemStack sample(String id) {
            return null;
        }

        @Override
        public List<ItemStack> create(String id, int amount) {
            return List.of();
        }

        @Override
        public boolean isEquipment(String id) {
            return false;
        }

        @Override
        public boolean isBound(ItemStack item) {
            return false;
        }

        @Override
        public String refusal(String id) {
            return "지금은 거래할 수 없는 상품입니다.";
        }

        @Override
        public void give(Player player, List<ItemStack> items) {
            boolean dropped = false;
            for (ItemStack item : items) {
                for (ItemStack left : player.getInventory().addItem(item).values()) {
                    player.getWorld().dropItem(player.getLocation(), left);
                    dropped = true;
                }
            }
            if (dropped) player.sendMessage("§c[!] 인벤토리 공간이 부족하여 남은 아이템이 바닥에 떨어졌습니다!");
        }
    };

    /** 예: "rpgitem:traveler_sword". 바닐라 아이템처럼 이름표가 없으면 null. */
    String idOf(ItemStack item);

    /** 창에 보여 줄 견본. 지금 만들 수 없는 이름이면 null. */
    ItemStack sample(String id);

    /** 장비는 하나마다 옵션을 새로 뽑는다. 만들 수 없는 이름이면 빈 목록. */
    List<ItemStack> create(String id, int amount);

    /** 하나마다 옵션이 다른 장비인지. */
    boolean isEquipment(String id);

    /** 유저가 상점에 팔 수 없게 묶인 장비인지. */
    boolean isBound(ItemStack item);

    /** 상점이 유저에게 팔 수 없는 이유. 팔 수 있으면 null. */
    String refusal(String id);

    /** 인벤토리에 들어가지 않은 것도 잃어버리지 않게 준다. */
    void give(Player player, List<ItemStack> items);
}
