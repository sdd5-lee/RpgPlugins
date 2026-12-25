package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.craft.ItemRef;
import org.rpg.rpgItem.craft.Recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 재료를 확인하고 제작하는 창. */
final class CraftMenu extends Menu {

    private static final int RESULT_SLOT = 13;
    /** 재료 칸. 레시피 편집 창과 같은 모양으로 놓는다. */
    static final int[] INGREDIENT_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    private static final int BACK_SLOT = 45;
    private static final int CRAFT_SLOT = 49;

    private final Menus menus;
    private final Forge forge;
    private final Recipe recipe;
    private final int page;

    CraftMenu(Menus menus, Forge forge, Recipe recipe, int page) {
        super(menus.plugin(), 6, "§8제작");
        this.menus = menus;
        this.forge = forge;
        this.recipe = recipe;
        this.page = page;
    }

    @Override
    protected void draw(Player player) {
        Content content = menus.content().get();
        set(RESULT_SLOT, Icons.amount(Icons.with(recipe.result().icon(menus.items(), content), resultLines(content)), recipe.amount()));
        for (int i = 0; i < recipe.ingredients().size(); i++) {
            Recipe.Ingredient ingredient = recipe.ingredients().get(i);
            set(INGREDIENT_SLOTS[i], Icons.amount(Icons.with(ingredient.item().icon(menus.items(), content),
                    List.of("§f가진 수 / 필요한 수", ForgeMenu.ingredientLine(menus, player, ingredient))), ingredient.amount()));
        }
        set(BACK_SLOT, button(Material.ARROW, "§f뒤로", List.of()));
        set(CRAFT_SLOT, button(Material.ANVIL, "§a제작하기", List.of("§6제작비 " + recipe.price() + "원",
                "§7재료는 인벤토리 뒤쪽 칸부터 씁니다.", "§7입고 있는 장비는 쓰지 않습니다.")));
    }

    private List<String> resultLines(Content content) {
        List<String> lines = new ArrayList<>();
        if (recipe.result() instanceof ItemRef.Registered(String id) && content.item(id) instanceof ItemDef.Equipment equipment
                && content.rule(equipment.grade()).options() > 0) {
            lines.add("§9랜덤 옵션 " + content.rule(equipment.grade()).options() + "개가 붙습니다.");
        }
        lines.add("§7개수: " + recipe.amount());
        return lines;
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot == BACK_SLOT) {
            new ForgeMenu(menus, forge, page).open(player);
        } else if (slot == CRAFT_SLOT) {
            Map<Integer, ItemStack> used = menus.crafts().usedEquipment(player, recipe);
            if (used.isEmpty()) {
                craft(player, used);
                refresh(player);
                return;
            }
            List<String> lines = new ArrayList<>();
            used.forEach((at, item) -> lines.add(" " + item.getItemMeta().getDisplayName() + " §7(" + place(at) + ")"));
            lines.add("§7옵션과 룬도 함께 사라집니다.");
            lines.add("§7다른 장비를 쓰려면 이 장비를 창고에 넣어 두세요.");
            new ConfirmMenu(plugin(), "§8제작 확인", "§c이 장비를 재료로 쓸까요?", lines, () -> {
                craft(player, used);
                open(player);
            }, () -> open(player)).open(player);
        }
    }

    private void craft(Player player, Map<Integer, ItemStack> used) {
        if (menus.crafts().craft(player, recipe, forge, used)) player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1, 1);
    }

    /** 예: "핫바 3번째 칸" */
    private static String place(int slot) {
        return slot < 9 ? "핫바 " + (slot + 1) + "번째 칸" : "가방 " + slot / 9 + "번째 줄 " + (slot % 9 + 1) + "번째 칸";
    }
}
