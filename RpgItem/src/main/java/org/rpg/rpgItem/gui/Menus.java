package org.rpg.rpgItem.gui;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.craft.CraftService;
import org.rpg.rpgItem.craft.DismantleService;
import org.rpg.rpgItem.craft.Recipe;
import org.rpg.rpgItem.craft.RecipeBook;
import org.rpg.rpgItem.craft.RuneService;
import org.rpg.rpgItem.edit.AbilityEditor;
import org.rpg.rpgItem.edit.EquipmentEditor;
import org.rpg.rpgItem.item.ItemFactory;

import java.util.function.Supplier;

/** 창을 연다. 창들이 함께 쓰는 것을 묶어 둔다. */
public record Menus(Plugin plugin, Supplier<Content> content, ItemFactory items, RecipeBook book, CraftService crafts,
                    DismantleService dismantles, RuneService runes, RpgCoreApi core, EquipmentEditor editor) {

    static final String PERMISSION = "rpgitem.admin";

    /** 바꾸기 직전에 관리자 권한을 다시 확인한다. 채팅으로 답하는 사이에 권한이 없어졌을 수 있다. */
    Editing editing() {
        return new Editing(plugin, core, PERMISSION);
    }

    public AbilityEditor abilities() {
        return new AbilityEditor(editor);
    }

    public void forge(Player player, Forge forge) {
        new ForgeMenu(this, forge).open(player);
    }

    public void dismantle(Player player) {
        new DismantleMenu(this).open(player);
    }

    public void rune(Player player) {
        new RuneMenu(this).open(player);
    }

    public void edit(Player player, Recipe recipe) {
        new RecipeEditMenu(this, recipe.name()).open(player);
    }

    public void recipeList(Player player) {
        new RecipeListMenu(this, player).open(player);
    }

    public void settings(Player player) {
        core.openSettings(player, plugin.getName());
    }

    public void editEquipment(Player player, String id) {
        new EquipmentEditMenu(this, id).open(player);
    }

    public void equipmentList(Player player) {
        new EquipmentListMenu(this, player).open(player);
    }

    /** @param keyword 처음에 넣어 둘 검색어. 비어 있으면 모두 보인다 */
    public void equipmentStorage(Player player, String keyword) {
        new EquipmentStorageMenu(this, keyword).open(player);
    }
}
