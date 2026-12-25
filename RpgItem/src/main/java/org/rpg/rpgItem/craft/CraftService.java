package org.rpg.rpgItem.craft;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgItem.link.Money;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** 제작과 조각 교환. 확인, 돈과 재료 빼기, 지급을 한 번에 처리한다. */
public final class CraftService {

    private final RecipeBook book;
    private final ItemFactory items;
    private final Supplier<Content> content;
    private final RpgCoreApi core;
    private final Money money;

    public CraftService(RecipeBook book, ItemFactory items, Supplier<Content> content, RpgCoreApi core, Money money) {
        this.book = book;
        this.items = items;
        this.content = content;
        this.core = core;
        this.money = money;
    }

    /** 지금 제작하면 재료로 사라질 장비와 인벤토리 칸. 만들기 전에 유저에게 물어본다. 재료가 모자라면 비어 있다. */
    public Map<Integer, ItemStack> usedEquipment(Player player, Recipe recipe) {
        Consumption plan = Consumption.plan(player, recipe.ingredients(), items);
        return plan.missing().isEmpty() ? plan.usedEquipment() : Map.of();
    }

    /**
     * @param shown     유저가 보고 있던 레시피. 그사이 관리자가 고쳤으면 만들지 않는다
     * @param confirmed 재료로 써도 된다고 한 장비. 그사이 달라졌으면 만들지 않는다
     */
    public boolean craft(Player player, Recipe shown, Forge forge, Map<Integer, ItemStack> confirmed) {
        if (!shown.equals(book.get(shown.name()))) return fail(player, "제작법이 바뀌었습니다. 다시 확인해 주세요.");
        if (!shown.availableAt(forge, content.get())) return fail(player, "여기서는 만들 수 없습니다.");

        Consumption plan = Consumption.plan(player, shown.ingredients(), items);
        if (!plan.missing().isEmpty()) {
            return fail(player, "재료가 부족합니다: " + plan.missing().entrySet().stream()
                    .map(entry -> entry.getKey().displayName(content.get()) + "§c " + entry.getValue() + "개")
                    .collect(Collectors.joining(", ")));
        }
        if (!plan.usedEquipment().equals(confirmed)) return fail(player, "재료로 쓸 장비가 바뀌어 취소했습니다. 다시 눌러 주세요.");
        List<ItemStack> results = create(shown);
        if (shown.price() > 0 && !money.pay(player, shown.price())) return fail(player, "돈이 부족합니다. (" + shown.price() + "원)");
        plan.apply(player);
        core.giveItems(player, results, forge.name());
        player.sendMessage("§a[제작] 만들었습니다: " + shown.result().displayName(content.get()));
        return true;
    }

    private List<ItemStack> create(Recipe recipe) {
        if (recipe.result() instanceof ItemRef.Registered(String id)) return items.create(id, recipe.amount());
        ItemStack single = recipe.result().icon(items, content.get());
        List<ItemStack> stacks = new ArrayList<>();
        for (int left = recipe.amount(); left > 0; left -= single.getMaxStackSize()) {
            ItemStack stack = single.clone();
            stack.setAmount(Math.min(left, single.getMaxStackSize()));
            stacks.add(stack);
        }
        return stacks;
    }

    /** 인벤토리에 있는 개수. 입고 있는 장비는 세지 않는다. */
    public int count(Player player, ItemRef ref) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && ref.matches(item, items)) total += item.getAmount();
        }
        return total;
    }

    private static boolean fail(Player player, String reason) {
        player.sendMessage("§c[제작] " + reason);
        return false;
    }
}
