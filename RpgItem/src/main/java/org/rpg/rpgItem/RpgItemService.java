package org.rpg.rpgItem;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.Trigger;
import org.rpg.rpgItem.equip.EffectEngine;
import org.rpg.rpgItem.equip.EquipmentTracker;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

record RpgItemService(Supplier<Content> content, ItemFactory items, EquipmentTracker tracker, EffectEngine effects,
                      RpgStatApi stats) implements RpgItemApi {

    @Override
    public Set<String> getIds() {
        return Collections.unmodifiableSet(content.get().items().keySet());
    }

    @Override
    public List<ItemStack> createItems(String id, int amount) {
        return items.create(id, amount);
    }

    @Override
    public ItemStack createSample(String id) {
        ItemDef def = content.get().item(id);
        return def == null ? null : items.sample(def);
    }

    @Override
    public boolean isEquipment(String id) {
        return content.get().item(id) instanceof ItemDef.Equipment;
    }

    @Override
    public String getId(ItemStack item) {
        return items.id(item);
    }

    @Override
    public Grade getGrade(ItemStack item) {
        ItemDef def = items.def(item);
        return def == null ? null : def.grade();
    }

    @Override
    public String getWeaponType(ItemStack item) {
        ItemDef.Equipment def = items.equipment(item);
        return def == null || def.weaponType() == null ? null : def.weaponType().id();
    }

    @Override
    public Map<String, String> getWeaponTypes() {
        Map<String, String> result = new LinkedHashMap<>();
        content.get().weaponTypes().values().forEach(type -> result.put(type.id(), type.name()));
        return result;
    }

    @Override
    public boolean isUsable(Player player, ItemStack item) {
        ItemDef.Equipment def = items.equipment(item);
        return def == null || stats.getLevel(player) >= def.requiredLevel();
    }

    @Override
    public void bind(ItemStack item) {
        items.bind(item);
    }

    @Override
    public boolean isBound(ItemStack item) {
        return items.isBound(item);
    }

    @Override
    public Set<String> getActiveEffects(Player player) {
        return tracker.activeEffects(player).stream().map(EffectDef::id).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void trigger(Player player, String trigger, LivingEntity target) {
        Trigger found = Trigger.find(trigger);
        if (found != null) effects.trigger(player, found, target);
    }

    @Override
    public boolean consumeMark(Player player, String mark) {
        return effects.consumeMark(player, mark);
    }
}
