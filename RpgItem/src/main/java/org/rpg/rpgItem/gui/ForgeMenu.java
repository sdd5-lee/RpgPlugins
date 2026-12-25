package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.craft.Recipe;

import java.util.ArrayList;
import java.util.List;

/** 대장간이나 조각 교환의 레시피 목록. */
final class ForgeMenu extends Menu {

    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    private static final int NEXT_SLOT = 53;

    private final Menus menus;
    private final Forge forge;
    private int page;
    private List<Recipe> shown = List.of();

    ForgeMenu(Menus menus, Forge forge, int page) {
        super(menus.plugin(), 6, "§8" + forge.name());
        this.menus = menus;
        this.forge = forge;
        this.page = page;
    }

    @Override
    protected void draw(Player player) {
        List<Recipe> all = menus.book().at(forge);
        int lastPage = Math.max(0, (all.size() - 1) / PAGE_SIZE);
        page = Math.clamp(page, 0, lastPage);
        shown = List.copyOf(all.subList(page * PAGE_SIZE, Math.min(all.size(), (page + 1) * PAGE_SIZE)));
        for (int i = 0; i < shown.size(); i++) {
            Recipe recipe = shown.get(i);
            List<String> lines = new ArrayList<>(List.of("§f재료"));
            for (Recipe.Ingredient ingredient : recipe.ingredients()) lines.add(ingredientLine(menus, player, ingredient));
            if (recipe.price() > 0) lines.add("§6제작비 " + recipe.price() + "원");
            lines.add("§e클릭하면 제작 창을 엽니다.");
            set(i, Icons.amount(Icons.with(recipe.result().icon(menus.items(), menus.content().get()), lines), recipe.amount()));
        }
        if (all.isEmpty()) set(22, button(Material.BARRIER, "§7만들 수 있는 것이 없습니다.", List.of()));
        if (page > 0) set(PREVIOUS_SLOT, button(Material.ARROW, "§f이전 쪽", List.of()));
        if (page < lastPage) set(NEXT_SLOT, button(Material.ARROW, "§f다음 쪽", List.of()));
    }

    /** 예: " 수정 조각 12 / 30" */
    static String ingredientLine(Menus menus, Player player, Recipe.Ingredient ingredient) {
        int have = menus.crafts().count(player, ingredient.item());
        return " " + ingredient.item().displayName(menus.content().get())
                + (have >= ingredient.amount() ? " §a" : " §c") + have + " / " + ingredient.amount();
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot < shown.size()) {
            new CraftMenu(menus, forge, shown.get(slot), page).open(player);
        } else if (slot == PREVIOUS_SLOT || slot == NEXT_SLOT) {
            page += slot == NEXT_SLOT ? 1 : -1;
            refresh(player);
        }
    }
}
