package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.craft.Recipe;

import java.util.ArrayList;
import java.util.List;

/** 대장간이나 조각 교환의 레시피 목록. */
final class ForgeMenu extends PagedMenu<Recipe> {

    private final Forge forge;

    ForgeMenu(Menus menus, Forge forge, int page) {
        super(menus, "§8" + forge.name(), page);
        this.forge = forge;
    }

    @Override
    List<Recipe> entries() {
        return menus.book().at(forge);
    }

    @Override
    protected void draw(Player player) {
        super.draw(player);
        if (entries().isEmpty()) set(22, button(Material.BARRIER, "§7만들 수 있는 것이 없습니다.", List.of()));
    }

    @Override
    ItemStack icon(Player player, Recipe recipe) {
        List<String> lines = new ArrayList<>(List.of("§f재료"));
        for (Recipe.Ingredient ingredient : recipe.ingredients()) lines.add(ingredientLine(menus, player, ingredient));
        if (recipe.price() > 0) lines.add("§6제작비 " + recipe.price() + "원");
        lines.add("§e클릭하면 제작 창을 엽니다.");
        return Icons.amount(Icons.with(recipe.result().icon(menus.items(), menus.content().get()), lines), recipe.amount());
    }

    /** 예: " 수정 조각 12 / 30" */
    static String ingredientLine(Menus menus, Player player, Recipe.Ingredient ingredient) {
        int have = menus.crafts().count(player, ingredient.item());
        return " " + ingredient.item().displayName(menus.content().get())
                + (have >= ingredient.amount() ? " §a" : " §c") + have + " / " + ingredient.amount();
    }

    @Override
    void onPick(Player player, Recipe recipe, ClickType click) {
        new CraftMenu(menus, forge, recipe, page).open(player);
    }
}
