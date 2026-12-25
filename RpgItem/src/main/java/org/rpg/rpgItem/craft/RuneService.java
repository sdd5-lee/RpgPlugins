package org.rpg.rpgItem.craft;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgItem.item.ItemText;
import org.rpg.rpgItem.link.Enchants;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 룬 넣기와 합치기. 실패 확률은 없다. */
public final class RuneService {

    public static final int MERGE_COUNT = 3;

    /**
     * 룬을 넣으면 어떻게 되는지.
     *
     * @param problem    넣을 수 없는 이유. 넣을 수 있으면 null
     * @param mustChoose 칸이 다 차서 바꿀 룬을 골라야 하는지
     * @param replaced   사라질 룬의 이름. 없으면 null
     */
    public record Check(String problem, boolean mustChoose, String replaced) {
        private static Check no(String problem) {
            return new Check(problem, false, null);
        }
    }

    private final ItemFactory items;
    private final Supplier<Content> content;
    private final RpgCoreApi core;
    private final Enchants enchants;

    /** @param enchants UtilityCore가 없으면 null */
    public RuneService(ItemFactory items, Supplier<Content> content, RpgCoreApi core, Enchants enchants) {
        this.items = items;
        this.content = content;
        this.core = core;
        this.enchants = enchants;
    }

    /** @param chosen 칸이 다 찼을 때 유저가 고른, 바꿀 룬. 고르지 않았으면 null */
    public Check check(ItemStack equipment, ItemStack runeItem, String chosen) {
        if (enchants == null) return Check.no("지금은 룬을 쓸 수 없습니다. 관리자에게 알려 주세요.");
        ItemDef.Equipment def = items.equipment(equipment);
        if (def == null || !(items.def(runeItem) instanceof ItemDef.Rune rune)) return Check.no("장비와 룬을 골라 주세요.");
        String enchant = rune.enchantFor(def);
        if (enchant == null) return Check.no("이 장비에는 넣을 수 없는 룬입니다.");
        int max = enchants.maxLevel(enchant);
        if (max == 0) return Check.no("지금은 쓸 수 없는 룬입니다. 관리자에게 알려 주세요.");
        if (rune.tier() > max) return Check.no(enchant + "의 최대 레벨은 " + max + "입니다. 더 낮은 단계의 룬을 넣어 주세요.");
        if (enchants.level(equipment, enchant) >= rune.tier()) return Check.no("같은 단계이거나 더 높은 인챈트가 이미 있습니다.");

        List<String> current = items.data(equipment).runes();
        for (String id : current) {
            if (content.get().item(id) instanceof ItemDef.Rune old && old.kind().equals(rune.kind())) return new Check(null, false, id);
        }
        if (current.size() < content.get().rule(def.grade()).runeSlots()) return new Check(null, false, null);
        if (current.isEmpty()) return Check.no("룬을 넣을 자리가 없습니다.");
        return current.contains(chosen) ? new Check(null, false, chosen) : new Check(null, true, null);
    }

    /**
     * 룬을 넣는다. 고른 뒤에 아이템이 달라졌으면 아무것도 하지 않는다.
     *
     * @param chosen {@link #check}와 같다
     */
    public boolean insert(Player player, int equipmentSlot, ItemStack equipment, int runeSlot, ItemStack runeItem, String chosen) {
        if (!equipment.equals(player.getInventory().getItem(equipmentSlot)) || !runeItem.equals(player.getInventory().getItem(runeSlot))) {
            return fail(player, "고른 아이템이 바뀌어 취소했습니다. 다시 골라 주세요.");
        }
        Check check = check(equipment, runeItem, chosen);
        if (check.problem() != null) return fail(player, check.problem());
        if (check.mustChoose()) return fail(player, "바꿀 룬을 골라 주세요.");

        ItemStack result = equipment.clone();
        ItemDef.Equipment def = items.equipment(result);
        ItemDef.Rune rune = (ItemDef.Rune) items.def(runeItem);
        String enchant = rune.enchantFor(def);
        List<String> runes = new ArrayList<>(items.data(result).runes());
        if (check.replaced() != null) {
            runes.remove(check.replaced());
            if (content.get().item(check.replaced()) instanceof ItemDef.Rune old && old.enchantFor(def) != null) {
                enchants.remove(result, old.enchantFor(def));
            }
        }
        runes.add(rune.id());
        items.setRunes(result, runes);
        enchants.apply(result, enchant, rune.tier());

        ItemStack left = runeItem.clone();
        left.setAmount(left.getAmount() - 1);
        player.getInventory().setItem(runeSlot, left.getAmount() > 0 ? left : null);
        player.getInventory().setItem(equipmentSlot, result);
        player.sendMessage("§d[룬] 넣었습니다: " + ItemText.name(content.get(), rune) + " §7(" + enchant + " " + rune.tier() + ")");
        return true;
    }

    /** 같은 룬 3개를 다음 단계 1개로 바꾼다. */
    public boolean merge(Player player, ItemStack runeItem) {
        if (!(items.def(runeItem) instanceof ItemDef.Rune rune)) return fail(player, "합칠 룬을 골라 주세요.");
        if (rune.tier() >= ItemDef.Rune.MAX_TIER) return fail(player, "가장 높은 단계의 룬입니다.");
        Consumption plan = Consumption.plan(player,
                List.of(new Recipe.Ingredient(new ItemRef.Registered(rune.id()), MERGE_COUNT)), items);
        if (!plan.missing().isEmpty()) return fail(player, "같은 단계의 룬이 " + MERGE_COUNT + "개 있어야 합니다.");
        ItemDef next = content.get().item(ItemDef.Rune.id(rune.kind(), rune.tier() + 1));
        plan.apply(player);
        core.giveItems(player, items.create(next.id(), 1), "룬 합치기");
        player.sendMessage("§d[룬] 합쳤습니다: " + ItemText.name(content.get(), next));
        return true;
    }

    private static boolean fail(Player player, String reason) {
        player.sendMessage("§c[룬] " + reason);
        return false;
    }
}
