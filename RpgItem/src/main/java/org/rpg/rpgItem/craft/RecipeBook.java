package org.rpg.rpgItem.craft;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.item.ItemFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** recipes.yml. 게임에서 고칠 때마다 저장한다. */
public final class RecipeBook {

    private static final Pattern NAME = Pattern.compile("[가-힣A-Za-z0-9_-]+");
    private static final int FIRST_KEY = 10;

    private final Path file;
    private final FileSaver saver;
    private final ItemFactory items;
    private final Logger logger;

    private Content content;
    /** 읽지 못한 레시피도 그대로 들어 있어서, 저장해도 사라지지 않는다. */
    private YamlConfiguration yaml = new YamlConfiguration();
    private Map<String, Recipe> recipes = new LinkedHashMap<>();

    public RecipeBook(Path file, FileSaver saver, ItemFactory items, Logger logger) {
        this.file = file;
        this.saver = saver;
        this.items = items;
        this.logger = logger;
    }

    /** 파일이 깨졌으면 예외를 던지고 지금 내용을 그대로 둔다. */
    public void load(Content newContent) throws IOException, InvalidConfigurationException {
        YamlConfiguration next = new YamlConfiguration();
        next.loadFromString(saver.read(file));
        yaml = next;
        use(newContent);
    }

    /** 파일은 그대로 두고, 장비가 바뀐 새 내용으로 레시피를 다시 확인한다. */
    public void use(Content newContent) {
        content = newContent;
        Map<String, Recipe> parsed = new LinkedHashMap<>();
        ConfigurationSection section = yaml.getConfigurationSection("recipes");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                try {
                    parsed.put(name, parse(name, section.getConfigurationSection(name)));
                } catch (IllegalArgumentException e) {
                    logger.warning("[recipes.yml] " + name + ": " + e.getMessage() + ". 이 레시피는 숨깁니다. 파일에는 남아 있습니다.");
                }
            }
        }
        recipes = parsed;
    }

    private Recipe parse(String name, ConfigurationSection section) {
        if (section == null) throw new IllegalArgumentException("값이 비어 있습니다");
        Set<String> stations = new LinkedHashSet<>(section.getStringList("station"));
        for (String station : stations) {
            if (!content.forges().containsKey(station)) throw new IllegalArgumentException("없는 장소입니다: " + station);
        }
        List<Recipe.Ingredient> ingredients = new ArrayList<>();
        ConfigurationSection list = section.getConfigurationSection("ingredients");
        if (list != null) {
            for (String key : list.getKeys(false)) {
                ConfigurationSection raw = list.getConfigurationSection(key);
                int amount = raw == null ? 0 : raw.getInt("amount", 1);
                if (amount < 1) throw new IllegalArgumentException("재료 " + key + "의 개수가 잘못되었습니다");
                ingredients.add(new Recipe.Ingredient(readItem(raw), amount));
            }
        }
        ConfigurationSection result = section.getConfigurationSection("result");
        if (result == null) throw new IllegalArgumentException("result가 없습니다");
        return checked(new Recipe(name, stations, section.getLong("price"), ingredients, readItem(result), result.getInt("amount", 1)));
    }

    /** itemId가 있으면 base64보다 먼저 쓴다. */
    private ItemRef readItem(ConfigurationSection section) {
        String id = section.getString("itemId");
        if (id != null) return ItemRef.parse(id, content);
        String base64 = section.getString("base64");
        if (base64 == null) throw new IllegalArgumentException("itemId나 base64가 없습니다");
        return new ItemRef.Exact(ItemBase64.decode(base64));
    }

    /** 보스 조각은 보스에게서만 나와야 한다(P3). */
    private Recipe checked(Recipe recipe) {
        if (recipe.result() instanceof ItemRef.Registered(String id)) {
            ItemDef def = content.item(id);
            if (def == null) throw new IllegalArgumentException("없는 아이템입니다: " + id);
            if (def instanceof ItemDef.MaterialItem material && material.bossShard()) {
                throw new IllegalArgumentException("보스 조각은 제작할 수 없습니다");
            }
        }
        return recipe;
    }

    // ---- 조회 ----

    public Collection<Recipe> all() {
        return Collections.unmodifiableCollection(recipes.values());
    }

    /** 없거나 잘못된 레시피면 null. */
    public Recipe get(String name) {
        return recipes.get(name);
    }

    public List<Recipe> at(Forge forge) {
        return recipes.values().stream().filter(recipe -> recipe.availableAt(forge, content)).toList();
    }

    /** 이 장비를 대장간에서 만드는 레시피 중 처음 것. 조각 교환은 뺀다. 없으면 null. */
    public Recipe producing(String equipmentId) {
        ItemRef target = new ItemRef.Registered(equipmentId);
        for (Recipe recipe : recipes.values()) {
            if (recipe.result().equals(target)
                    && content.forges().values().stream().anyMatch(forge -> !forge.exchange() && recipe.availableAt(forge, content))) return recipe;
        }
        return null;
    }

    // ---- 고치기 ----

    /**
     * 결과만 있는 레시피를 만든다.
     *
     * @throws IllegalArgumentException 쓸 수 없는 이름이거나 이미 있으면
     */
    public Recipe create(String name, ItemStack result) {
        Recipe recipe = new Recipe(name, Set.of(), 0, List.of(), ItemRef.of(result, items), result.getAmount());
        create(recipe);
        return recipe;
    }

    /** @throws IllegalArgumentException 쓸 수 없는 이름이거나 이미 있으면 */
    public void create(Recipe recipe) {
        if (!NAME.matcher(recipe.name()).matches()) throw new IllegalArgumentException("이름에는 한글, 영어, 숫자, -, _만 쓸 수 있습니다");
        if (yaml.contains("recipes." + recipe.name())) throw new IllegalArgumentException("이미 있는 이름입니다: " + recipe.name());
        put(recipe);
    }

    /**
     * 같은 이름의 레시피를 바꾸고 저장한다.
     *
     * @throws IllegalArgumentException 만들 수 없는 결과면
     */
    public void put(Recipe recipe) {
        checked(recipe);
        String path = "recipes." + recipe.name();
        yaml.set(path, null);
        if (!recipe.stations().isEmpty()) yaml.set(path + ".station", new ArrayList<>(recipe.stations()));
        yaml.set(path + ".price", recipe.price());
        int key = FIRST_KEY;
        for (Recipe.Ingredient ingredient : recipe.ingredients()) {
            writeItem(path + ".ingredients." + key++, ingredient.item(), ingredient.amount());
        }
        writeItem(path + ".result", recipe.result(), recipe.amount());
        recipes.put(recipe.name(), recipe);
        save();
    }

    private void writeItem(String path, ItemRef ref, int amount) {
        yaml.set(path + ".itemName", ref.displayName(content).replaceAll("§.", ""));
        yaml.set(path + ".amount", amount);
        if (ref.text() != null) yaml.set(path + ".itemId", ref.text());
        else if (ref instanceof ItemRef.Exact(ItemStack item)) yaml.set(path + ".base64", ItemBase64.encode(item));
    }

    public boolean remove(String name) {
        if (!yaml.contains("recipes." + name)) return false;
        yaml.set("recipes." + name, null);
        recipes.remove(name);
        save();
        return true;
    }

    private void save() {
        saver.write(file, yaml.saveToString());
    }
}
