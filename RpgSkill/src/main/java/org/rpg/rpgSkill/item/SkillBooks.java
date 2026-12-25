package org.rpg.rpgSkill.item;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.ItemSource;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.ArrayList;
import java.util.List;

/** 우클릭하면 스킬을 배우는 책. RpgCore에서는 "rpgskill:스킬id"로 부른다. */
public final class SkillBooks implements ItemSource, Listener {

    private final NamespacedKey key;
    private final SkillService service;

    public SkillBooks(Plugin plugin, SkillService service) {
        this.key = new NamespacedKey(plugin, "book");
        this.service = service;
    }

    @Override
    public ItemStack create(String name) {
        SkillDefinition skill = service.registry().get(name);
        if (skill == null || skill.auto()) return null; // 저절로 열리는 스킬은 책으로 배울 수 없다
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§b스킬북: " + skill.name());
        List<String> lore = new ArrayList<>();
        skill.describe(1).forEach(line -> lore.add("§7" + line));
        lore.add("");
        lore.add("§e우클릭하여 배우기");
        meta.setLore(lore);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, skill.id());
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public boolean matches(String name, ItemStack item) {
        return name.equals(skillOf(item));
    }

    @Override
    public String nameOf(ItemStack item) {
        return skillOf(item);
    }

    private String skillOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    // 허공을 우클릭한 이벤트는 처음부터 취소된 상태로 오므로 ignoreCancelled를 쓰지 않고 아이템 사용이 막혔는지 본다
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.useItemInHand() == Event.Result.DENY) return;
        String id = skillOf(event.getItem());
        if (id == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !service.isLoaded(player)) return;

        SkillDefinition skill = service.registry().get(id);
        if (skill == null) {
            player.sendMessage("§c[스킬] 지금은 배울 수 없는 스킬입니다.");
        } else if (service.isLearned(player, id)) {
            player.sendMessage("§c[스킬] 이미 배운 스킬입니다.");
        } else if (!service.unmet(player, skill).isEmpty()) {
            player.sendMessage("§c[스킬] 조건이 부족합니다: " + String.join(", ", service.unmet(player, skill)));
        } else if (service.grantSkill(player, id)) {
            ItemStack held = player.getInventory().getItemInMainHand();
            held.setAmount(held.getAmount() - 1);
        }
    }
}
