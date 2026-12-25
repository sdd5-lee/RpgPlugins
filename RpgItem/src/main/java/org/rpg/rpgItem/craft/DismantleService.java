package org.rpg.rpgItem.craft;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgItem.link.Money;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/** 장비를 돈과 재료로 바꾼다. 재료는 그 장비의 레시피에 들어가는 것의 일부다. */
public final class DismantleService {

    /** @param materials 재료 이름과 개수 */
    public record Yield(long money, Map<String, Integer> materials) {
        public int materialCount() {
            return materials.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    private final RecipeBook book;
    private final ItemFactory items;
    private final Supplier<Content> content;
    private final RpgCoreApi core;
    private final Money money;

    public DismantleService(RecipeBook book, ItemFactory items, Supplier<Content> content, RpgCoreApi core, Money money) {
        this.book = book;
        this.items = items;
        this.content = content;
        this.core = core;
        this.money = money;
    }

    public Yield preview(Collection<ItemStack> equipment) {
        long total = 0;
        Map<String, Integer> materials = new TreeMap<>();
        for (ItemStack item : equipment) {
            ItemDef.Equipment def = items.equipment(item);
            // 거래할 수 없는 장비는 다시 받을 수 있는 것이라 값이 없다. 버릴 수 없으니 분해로 없앤다
            if (def == null || items.isBound(item)) continue;
            total += content.get().rule(def.grade()).money(def.level());
            Recipe recipe = book.producing(def.id());
            if (recipe == null) continue;
            for (Recipe.Ingredient ingredient : recipe.ingredients()) {
                // 재료로 쓴 장비와 보스 조각은 돌려주지 않는다(P3)
                if (!(ingredient.item() instanceof ItemRef.Registered(String id))
                        || !(content.get().item(id) instanceof ItemDef.MaterialItem material) || material.bossShard()) continue;
                // 0.29 x 100이 28.999…가 되는 오차를 메운다
                int amount = (int) (ingredient.amount() * content.get().dismantleRecipeRate() / recipe.amount() + 1e-9);
                if (amount > 0) materials.merge(id, amount, Integer::sum);
            }
        }
        return new Yield(total, materials);
    }

    /**
     * @param selected 인벤토리 칸과 고를 때의 아이템. 그사이 하나라도 달라졌으면 아무것도 하지 않는다
     */
    public boolean dismantle(Player player, Map<Integer, ItemStack> selected) {
        for (Map.Entry<Integer, ItemStack> entry : selected.entrySet()) {
            if (!entry.getValue().equals(player.getInventory().getItem(entry.getKey()))) {
                player.sendMessage("§c[분해] 고른 장비가 바뀌어 취소했습니다. 다시 골라 주세요.");
                return false;
            }
        }
        Yield result = preview(selected.values());
        selected.keySet().forEach(slot -> player.getInventory().setItem(slot, null));
        if (result.money() > 0) money.give(player, result.money());
        List<ItemStack> given = new ArrayList<>();
        result.materials().forEach((id, amount) -> given.addAll(items.create(id, amount)));
        core.giveItems(player, given, "분해");
        player.sendMessage("§a[분해] 장비 " + selected.size() + "개를 분해해 " + result.money() + "원과 재료 " + result.materialCount() + "개를 받았습니다.");
        return true;
    }
}
