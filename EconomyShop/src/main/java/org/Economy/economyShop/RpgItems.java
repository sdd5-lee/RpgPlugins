package org.Economy.economyShop;

import org.Economy.economyShop.shop.NamedItems;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.List;

/** RpgCore에 등록된 아이템을 상품으로 쓴다. RpgCore가 있을 때만 불러온다. */
final class RpgItems implements NamedItems {

    private static final String VANILLA = "minecraft:";
    private static final String ORIGIN = "상점";

    private final RpgCoreApi core = Bukkit.getServicesManager().load(RpgCoreApi.class);
    /** RpgItem이 없으면 null. */
    private final RpgEquipment equipment = Bukkit.getPluginManager().isPluginEnabled("RpgItem") ? new RpgEquipment() : null;

    /** 바닐라 아이템은 이름이나 인챈트를 붙여 팔 수 있으므로 등록한 그대로 다룬다. */
    @Override
    public String idOf(ItemStack item) {
        String id = core.findItemId(item);
        return id == null || id.startsWith(VANILLA) ? null : id;
    }

    @Override
    public ItemStack sample(String id) {
        if (isEquipment(id)) return equipment.sample(id);
        List<ItemStack> items = create(id, 1);
        return items.isEmpty() ? null : items.getFirst();
    }

    @Override
    public List<ItemStack> create(String id, int amount) {
        try {
            return core.createItems(id, amount);
        } catch (IllegalArgumentException e) {
            return List.of(); // 설정에서 지웠거나, 만드는 플러그인이 꺼져 있다
        }
    }

    @Override
    public boolean isEquipment(String id) {
        return equipment != null && equipment.contains(id);
    }

    @Override
    public boolean isBound(ItemStack item) {
        return equipment != null && equipment.isBound(item);
    }

    @Override
    public String refusal(String id) {
        if (sample(id) == null) return NONE.refusal(id);
        return isEquipment(id) && equipment.isTooHigh(id) ? "상점에서는 희귀 이하의 장비만 팔 수 있습니다." : null;
    }

    @Override
    public void give(Player player, List<ItemStack> items) {
        core.giveItems(player, items, ORIGIN);
    }
}
