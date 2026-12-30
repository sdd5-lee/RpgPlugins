package org.rpg.rpgSkill.hotbar;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.UseCooldownComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgSkill.player.DamageEstimate;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.ArrayList;
import java.util.List;

/** 핫바에 고정하는 스킬 아이콘. */
final class SkillIcons {

    private final Plugin plugin;
    private final NamespacedKey key;

    SkillIcons(Plugin plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "icon");
    }

    boolean isIcon(ItemStack item) {
        return signature(item) != null;
    }

    /** 아이콘에 적어 둔 내용. 아이콘이 아니면 null. */
    String signature(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    static String signatureOf(int slot, String key, SkillDefinition skill, int level, DamageEstimate damage) {
        if (skill == null) return slot + ":" + key + ":empty";
        return slot + ":" + key + ":" + skill.id() + ":" + level + (damage == null ? "" : ":" + damage.normal() + ":" + damage.critical());
    }

    /**
     * @param keyName 이 칸을 쓰는 조작의 이름
     * @param damage  설명에 적을 피해. 없으면 null
     */
    ItemStack create(int slot, String keyName, SkillDefinition skill, int level, DamageEstimate damage) {
        ItemStack item = new ItemStack(skill == null ? Material.GRAY_DYE : skill.icon());
        ItemMeta meta = item.getItemMeta();
        List<String> lore = new ArrayList<>();
        if (skill == null) {
            meta.setDisplayName("§7빈 스킬 칸 §8[" + keyName + "]");
            lore.add("§8/스킬에서 등록할 수 있습니다.");
        } else {
            meta.setDisplayName("§e[" + keyName + "] §a" + skill.name() + " §7Lv." + level);
            skill.describe(level).forEach(line -> lore.add("§7" + line));
            if (damage != null) lore.addAll(damage.lines());
        }
        meta.setLore(lore);
        meta.setMaxStackSize(1);
        meta.addItemFlags(ItemFlag.values());
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, signatureOf(slot, keyName, skill, level, damage));
        // 칸마다 다른 묶음이라서, 같은 재료를 쓰는 아이콘도 재사용 대기가 따로 보인다
        UseCooldownComponent cooldown = meta.getUseCooldown();
        cooldown.setCooldownSeconds(1);
        cooldown.setCooldownGroup(new NamespacedKey(plugin, "slot_" + slot));
        meta.setUseCooldown(cooldown);
        item.setItemMeta(meta);
        return item;
    }
}
