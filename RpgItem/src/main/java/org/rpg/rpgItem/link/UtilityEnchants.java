package org.rpg.rpgItem.link;

import org.Economy.utilityCore.UtilityCore;
import org.Economy.utilityCore.nbtenchant.manager.EnchantManager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.LinkedHashMap;
import java.util.Map;

/** UtilityCore의 클래스를 쓰므로 그 플러그인이 있을 때만 만든다. */
public final class UtilityEnchants implements Enchants {

    private final EnchantManager manager;

    public UtilityEnchants(Plugin utilityCore) {
        this.manager = ((UtilityCore) utilityCore).getEnchantManager();
    }

    @Override
    public Map<String, String> all() {
        Map<String, String> result = new LinkedHashMap<>();
        for (EnchantManager.EnchantInfo enchant : manager.getAllEnchants()) {
            result.put(enchant.name, enchant.name + " §7" + enchant.category + ", 최대 " + enchant.maxLevel + "레벨. " + enchant.description);
        }
        return result;
    }

    @Override
    public int maxLevel(String enchant) {
        return manager.isValidEnchant(enchant) ? manager.getMaxLevel(enchant) : 0;
    }

    @Override
    public int level(ItemStack item, String enchant) {
        return manager.getEnchantLevel(item, enchant);
    }

    @Override
    public void apply(ItemStack item, String enchant, int level) {
        manager.applyCustomEnchant(item, enchant, level);
    }

    @Override
    public void remove(ItemStack item, String enchant) {
        manager.removeEnchantCompletely(item, enchant);
    }
}
