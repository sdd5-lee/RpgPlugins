package org.rpg.rpgItem.craft;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.file.FileSaver;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.content.ItemDef;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/** custom-materials.yml. 게임에서 손에 든 아이템을 재료로 등록한다. */
public final class CustomMaterials {

    private final Path file;
    private final FileSaver saver;
    private final Logger logger;
    private YamlConfiguration yaml = new YamlConfiguration();
    private List<ItemDef.MaterialItem> materials = List.of();

    public CustomMaterials(Path file, FileSaver saver, Logger logger) {
        this.file = file;
        this.saver = saver;
        this.logger = logger;
    }

    /** 파일이 깨졌으면 예외를 던지고 지금 내용을 그대로 둔다. */
    public void load() throws IOException, InvalidConfigurationException {
        YamlConfiguration next = new YamlConfiguration();
        next.loadFromString(saver.read(file));
        yaml = next;
        List<ItemDef.MaterialItem> found = new ArrayList<>();
        for (String id : yaml.getKeys(false)) {
            try {
                ItemStack item = ItemBase64.decode(yaml.getString(id + ".base64", ""));
                found.add(new ItemDef.MaterialItem(id, yaml.getString(id + ".itemName", id), item.getType(), Grade.COMMON,
                        List.of(), null, false, false, item));
            } catch (IllegalArgumentException e) {
                logger.warning("[custom-materials.yml] " + id + ": " + e.getMessage() + ". 이 재료는 쓰지 않습니다.");
            }
        }
        materials = List.copyOf(found);
    }

    /** 마지막으로 읽은 재료. */
    public List<ItemDef.MaterialItem> materials() {
        return materials;
    }

    public void put(String id, ItemStack item) {
        ItemStack single = item.clone();
        single.setAmount(1);
        boolean named = single.hasItemMeta() && single.getItemMeta().hasDisplayName();
        yaml.set(id + ".itemName", named ? single.getItemMeta().getDisplayName() : single.getType().getKey().getKey());
        yaml.set(id + ".base64", ItemBase64.encode(single));
        saver.write(file, yaml.saveToString());
    }

    public boolean remove(String id) {
        if (!yaml.contains(id)) return false;
        yaml.set(id, null);
        saver.write(file, yaml.saveToString());
        return true;
    }

    public List<String> ids() {
        return List.copyOf(yaml.getKeys(false));
    }
}
