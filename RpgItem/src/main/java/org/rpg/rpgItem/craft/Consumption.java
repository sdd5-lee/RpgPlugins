package org.rpg.rpgItem.craft;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.item.ItemFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 인벤토리에서 재료를 뺀 결과를 미리 계산한다. 하나라도 모자라면 아무것도 빼지 않는다.
 * 핫바를 마지막에 쓰도록 뒤쪽 칸부터 뺀다. 입고 있는 장비와 보조 손은 쓰지 않는다.
 */
final class Consumption {

    private final ItemStack[] contents;
    private final Map<ItemRef, Integer> missing = new LinkedHashMap<>();
    private final Map<Integer, ItemStack> usedEquipment = new TreeMap<>();

    private Consumption(ItemStack[] contents) {
        this.contents = contents;
    }

    static Consumption plan(Player player, List<Recipe.Ingredient> ingredients, ItemFactory items) {
        ItemStack[] copy = player.getInventory().getStorageContents();
        for (int i = 0; i < copy.length; i++) copy[i] = copy[i] == null ? null : copy[i].clone();
        Consumption plan = new Consumption(copy);
        // "전설 검 아무거나"가 따로 지정된 검을 먼저 가져가지 않게, 정해진 재료부터 뺀다
        List<Recipe.Ingredient> ordered = new ArrayList<>(ingredients);
        ordered.sort(Comparator.comparing(ingredient -> ingredient.item() instanceof ItemRef.AnyWeapon));
        for (Recipe.Ingredient ingredient : ordered) plan.take(ingredient, items);
        return plan;
    }

    private void take(Recipe.Ingredient ingredient, ItemFactory items) {
        int left = ingredient.amount();
        for (int slot = contents.length - 1; slot >= 0 && left > 0; slot--) {
            ItemStack item = contents[slot];
            if (item == null || !ingredient.item().matches(item, items)) continue;
            int used = Math.min(left, item.getAmount());
            left -= used;
            if (items.equipment(item) != null) usedEquipment.put(slot, item.clone());
            if (used == item.getAmount()) contents[slot] = null;
            else item.setAmount(item.getAmount() - used);
        }
        if (left > 0) missing.put(ingredient.item(), left);
    }

    /** 모자란 재료와 개수. */
    Map<ItemRef, Integer> missing() {
        return missing;
    }

    /** 재료로 사라질 장비와 그 칸. */
    Map<Integer, ItemStack> usedEquipment() {
        return usedEquipment;
    }

    void apply(Player player) {
        if (!missing.isEmpty()) throw new IllegalStateException("재료가 모자란데 빼려고 했습니다");
        player.getInventory().setStorageContents(contents);
    }
}
