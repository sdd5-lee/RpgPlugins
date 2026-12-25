package org.rpg.rpgItem.craft;

import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.content.ItemDef;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 제작법 하나. 고칠 때는 새로 만들어 {@link RecipeBook#put}으로 바꾼다.
 *
 * @param stations 만드는 곳. 비어 있으면 등급별 장소 규칙을 따른다
 */
public record Recipe(String name, Set<String> stations, long price, List<Ingredient> ingredients, ItemRef result, int amount) {

    public static final int MAX_INGREDIENTS = 14;
    public static final long MAX_PRICE = 1_000_000_000_000L;

    public record Ingredient(ItemRef item, int amount) {
    }

    public Recipe {
        stations = Set.copyOf(stations);
        ingredients = List.copyOf(ingredients);
        if (price < 0) throw new IllegalArgumentException("제작비는 0 이상이어야 합니다");
        if (amount < 1) throw new IllegalArgumentException("결과의 개수는 1 이상이어야 합니다");
        if (ingredients.size() > MAX_INGREDIENTS) throw new IllegalArgumentException("재료는 " + MAX_INGREDIENTS + "종류까지만 넣을 수 있습니다");
        if (result instanceof ItemRef.AnyWeapon) throw new IllegalArgumentException("결과는 정해진 아이템이어야 합니다");
    }

    /** 재료를 다 정했고 이 장소에서 만들 수 있는지. */
    public boolean availableAt(Forge forge, Content content) {
        if (ingredients.isEmpty()) return false;
        if (stations.isEmpty() ? forge.exchange() : !stations.contains(forge.name())) return false;
        if (forge.exchange() || !(result instanceof ItemRef.Registered(String id))) return true;
        return !(content.item(id) instanceof ItemDef.Equipment equipment)
                || content.rule(equipment.grade()).forges().contains(forge.name());
    }

    public Recipe withPrice(long newPrice) {
        return new Recipe(name, stations, newPrice, ingredients, result, amount);
    }

    public Recipe withStations(Set<String> newStations) {
        return new Recipe(name, newStations, price, ingredients, result, amount);
    }

    public Recipe toggleStation(String station) {
        Set<String> next = new LinkedHashSet<>(stations);
        if (!next.remove(station)) next.add(station);
        return withStations(next);
    }

    public Recipe withResult(ItemRef newResult, int newAmount) {
        return new Recipe(name, stations, price, ingredients, newResult, newAmount);
    }

    /** 같은 재료가 있으면 개수를 더한다. 합이 0 이하면 뺀다. */
    public Recipe addIngredient(ItemRef item, int delta) {
        List<Ingredient> next = new ArrayList<>();
        boolean found = false;
        for (Ingredient ingredient : ingredients) {
            if (!ingredient.item().equals(item)) {
                next.add(ingredient);
                continue;
            }
            found = true;
            if (ingredient.amount() + delta > 0) next.add(new Ingredient(item, ingredient.amount() + delta));
        }
        if (!found && delta > 0) next.add(new Ingredient(item, delta));
        return new Recipe(name, stations, price, next, result, amount);
    }
}
