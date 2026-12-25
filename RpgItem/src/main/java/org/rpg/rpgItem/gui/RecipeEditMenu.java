package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.craft.ItemRef;
import org.rpg.rpgItem.craft.Recipe;

import java.util.List;
import java.util.function.Supplier;

/** 관리자가 레시피를 고치는 창. 바꿀 때마다 바로 저장한다. */
final class RecipeEditMenu extends Menu {

    private static final int RESULT_SLOT = 13;
    private static final int FIRST_FORGE_SLOT = 36;
    private static final int MAX_FORGES = 9;
    private static final int BACK_SLOT = 45;
    private static final int PRICE_SLOT = 47;
    private static final int HELP_SLOT = 49;
    private static final int DELETE_SLOT = 53;
    private static final int BIG_STEP = 10;

    private final Menus menus;
    private final String name;

    RecipeEditMenu(Menus menus, String name) {
        super(menus.plugin(), 6, "§8제작법: " + name);
        this.menus = menus;
        this.name = name;
    }

    @Override
    protected void draw(Player player) {
        set(BACK_SLOT, button(Material.OAK_DOOR, "§f뒤로", List.of("§7제작법 목록")));
        Recipe recipe = menus.book().get(name);
        if (recipe == null) {
            set(22, button(Material.BARRIER, "§c삭제된 제작법입니다.", List.of()));
            return;
        }
        Content content = menus.content().get();
        set(RESULT_SLOT, Icons.amount(Icons.with(recipe.result().icon(menus.items(), content),
                List.of("§f결과 §e" + recipe.amount() + "개", "§7왼쪽 +1 · 오른쪽 -1")), recipe.amount()));
        for (int i = 0; i < CraftMenu.INGREDIENT_SLOTS.length; i++) {
            if (i >= recipe.ingredients().size()) {
                set(CraftMenu.INGREDIENT_SLOTS[i], button(Material.GRAY_STAINED_GLASS_PANE, "§8재료 칸", List.of()));
                continue;
            }
            Recipe.Ingredient ingredient = recipe.ingredients().get(i);
            set(CraftMenu.INGREDIENT_SLOTS[i], Icons.amount(Icons.with(ingredient.item().icon(menus.items(), content),
                    List.of("§f필요한 수 §e" + ingredient.amount() + "개", "§7왼쪽 +1 · 오른쪽 -1", "§7쉬프트+왼쪽 +10 · 쉬프트+오른쪽 빼기")),
                    ingredient.amount()));
        }
        List<Forge> forges = forges();
        for (int i = 0; i < forges.size(); i++) {
            boolean on = recipe.stations().contains(forges.get(i).name());
            set(FIRST_FORGE_SLOT + i, button(on ? Material.LIME_DYE : Material.GRAY_DYE, (on ? "§a" : "§7") + forges.get(i).name(),
                    List.of("§7하나도 켜지 않으면 등급별 장소를 따릅니다.")));
        }
        set(PRICE_SLOT, button(Material.GOLD_INGOT, "§6제작비 " + recipe.price() + "원", List.of("§7클릭하면 채팅으로 입력합니다.")));
        set(HELP_SLOT, button(Material.BOOK, "§f사용법", List.of("§7아래 인벤토리의 아이템을",
                "§7왼쪽 클릭: 묶음 개수만큼 재료로 추가", "§7오른쪽 클릭: 결과로 정하기", "§7아이템은 사라지지 않고, 바꾸면 바로 저장됩니다.")));
        set(DELETE_SLOT, button(Material.LAVA_BUCKET, "§c삭제", List.of()));
    }

    private List<Forge> forges() {
        return menus.content().get().forges().values().stream().limit(MAX_FORGES).toList();
    }

    @Override
    protected void onOwnClick(Player player, int slot, ClickType click) {
        Recipe recipe = menus.book().get(name);
        ItemStack item = player.getInventory().getItem(slot);
        if (recipe == null || item == null || item.getType().isAir()) return;
        ItemRef ref = ItemRef.of(item, menus.items());
        if (click.isRightClick()) update(player, () -> recipe.withResult(ref, item.getAmount()));
        else if (click.isLeftClick()) update(player, () -> recipe.addIngredient(ref, item.getAmount()));
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        Recipe recipe = menus.book().get(name);
        if (slot == BACK_SLOT) {
            menus.recipeList(player);
        } else if (recipe == null) {
            return;
        } else if (slot == RESULT_SLOT) {
            update(player, () -> recipe.withResult(recipe.result(), Math.max(1, recipe.amount() + (click.isRightClick() ? -1 : 1))));
        } else if (slot >= FIRST_FORGE_SLOT && slot < FIRST_FORGE_SLOT + forges().size()) {
            update(player, () -> recipe.toggleStation(forges().get(slot - FIRST_FORGE_SLOT).name()));
        } else if (slot == PRICE_SLOT) {
            ChatPrompt.ask(plugin(), player, "제작비를 숫자로 입력하세요.", text -> {
                update(player, () -> current().withPrice(price(text)));
                open(player);
            }, () -> open(player));
        } else if (slot == DELETE_SLOT) {
            new ConfirmMenu(plugin(), "§8제작법 삭제", "§c" + name + " 제작법을 지울까요?", List.of(), () -> {
                if (menus.editing().run(player, () -> menus.book().remove(name))) {
                    player.sendMessage("§a[제작관리] " + name + " 제작법을 지웠습니다.");
                }
                menus.recipeList(player);
            }, () -> open(player)).open(player);
        } else {
            for (int i = 0; i < recipe.ingredients().size(); i++) {
                if (CraftMenu.INGREDIENT_SLOTS[i] != slot) continue;
                Recipe.Ingredient ingredient = recipe.ingredients().get(i);
                int delta = switch (click) {
                    case SHIFT_LEFT -> BIG_STEP;
                    case SHIFT_RIGHT -> -ingredient.amount();
                    case RIGHT -> -1;
                    default -> 1;
                };
                update(player, () -> recipe.addIngredient(ingredient.item(), delta));
                return;
            }
        }
    }

    /** 채팅으로 답하는 사이에 지워졌을 수 있다. */
    private Recipe current() {
        Recipe recipe = menus.book().get(name);
        if (recipe == null) throw new IllegalArgumentException("그사이 지워진 제작법입니다.");
        return recipe;
    }

    private static long price(String text) {
        try {
            long price = Long.parseLong(text.replace(",", ""));
            if (price >= 0 && price <= Recipe.MAX_PRICE) return price;
        } catch (NumberFormatException ignored) {
            // 아래에서 알린다
        }
        throw new IllegalArgumentException("0부터 " + Recipe.MAX_PRICE + "까지의 정수로 적어 주세요: " + text);
    }

    private void update(Player player, Supplier<Recipe> change) {
        menus.editing().run(player, () -> menus.book().put(change.get()));
        refresh(player);
    }
}
