package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgItem.craft.Recipe;

import java.util.ArrayList;
import java.util.List;

/** 관리자가 고칠 제작법을 고르는 창. 자기 인벤토리의 아이템을 누르면 그것을 만드는 제작법이 생긴다. */
final class RecipeListMenu extends PagedMenu<Recipe> {

    private static final int HELP_SLOT = 47;
    private static final int HIDDEN_SLOT = 51;

    private final Menus menus;

    RecipeListMenu(Menus menus, Player player) {
        super(menus.plugin(), "§8제작법 목록", () -> menus.settings(player));
        this.menus = menus;
    }

    @Override
    protected List<Recipe> entries(Player player) {
        return List.copyOf(menus.book().all());
    }

    @Override
    protected ItemStack icon(Player player, Recipe recipe) {
        List<String> lines = new ArrayList<>(List.of("§f제작법 §e" + recipe.name()));
        for (Recipe.Ingredient ingredient : recipe.ingredients()) {
            lines.add("§7- " + ingredient.item().displayName(menus.content().get()) + " §7" + ingredient.amount() + "개");
        }
        if (recipe.ingredients().isEmpty()) lines.add("§c재료가 없어서 유저에게 보이지 않습니다.");
        lines.add("§6제작비 " + recipe.price() + "원");
        lines.add("§7장소: " + (recipe.stations().isEmpty() ? "등급별 장소" : String.join(", ", recipe.stations())));
        lines.add("§e클릭: 고치기 · Q: 지우기");
        return Icons.amount(Icons.with(recipe.result().icon(menus.items(), menus.content().get()), lines), recipe.amount());
    }

    @Override
    protected void drawExtra(Player player) {
        set(HELP_SLOT, button(Material.BOOK, "§a새로 만들기", List.of("§7만들 아이템을 아래 인벤토리에서 클릭하세요.", "§7아이템은 사라지지 않습니다.")));
        List<String> hidden = List.copyOf(menus.book().problems(menus.content().get()));
        if (hidden.isEmpty()) return;
        List<String> lines = new ArrayList<>(hidden.stream().limit(10).map(problem -> "§7- " + problem).toList());
        lines.add("§8/제작관리 삭제 <이름> 으로 지울 수 있습니다.");
        set(HIDDEN_SLOT, button(Material.BARRIER, "§c숨겨진 제작법 " + hidden.size() + "개", lines));
    }

    @Override
    protected void onPick(Player player, Recipe recipe, ClickType click) {
        if (click != ClickType.DROP && click != ClickType.CONTROL_DROP) {
            menus.edit(player, recipe);
            return;
        }
        new ConfirmMenu(plugin(), "§8제작법 삭제", "§c" + recipe.name() + " 제작법을 지울까요?", List.of(), () -> {
            menus.editing().run(player, () -> menus.book().remove(recipe.name()));
            show(player);
        }, () -> show(player)).open(player);
    }

    @Override
    protected void onOwnClick(Player player, int slot, ClickType click) {
        ItemStack item = player.getInventory().getItem(slot);
        if (item == null || item.getType().isAir()) return;
        ItemStack result = item.clone();
        ChatPrompt.ask(plugin(), player, "새 제작법의 이름을 입력하세요. 한글, 영어, 숫자, -, _만 쓸 수 있습니다.", name -> {
            if (menus.editing().run(player, () -> menus.book().create(name, result))) menus.edit(player, menus.book().get(name));
            else show(player);
        }, () -> show(player));
    }
}
