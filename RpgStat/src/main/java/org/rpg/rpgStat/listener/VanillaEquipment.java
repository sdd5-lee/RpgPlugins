package org.rpg.rpgStat.listener;

import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.StatModifier;
import org.rpg.rpgStat.core.Settings;
import org.rpg.rpgStat.core.StatService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 바닐라 무기, 방어구, 인챈트를 작은 스탯으로 바꿔 등록한다. RPG 장비는 건드리지 않는다. */
public final class VanillaEquipment {

    private static final String SOURCE = "rpgstat:vanilla";
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private final StatService service;
    private final Settings settings;
    private final Map<UUID, ItemStack[]> lastSeen = new HashMap<>();

    public VanillaEquipment(StatService service) {
        this.service = service;
        this.settings = service.settings();
    }

    /** 장비가 바뀌었을 때만 다시 계산한다. */
    public void refresh(Player player) {
        ItemStack[] current = new ItemStack[ARMOR.length + 1];
        current[0] = player.getInventory().getItemInMainHand();
        for (int i = 0; i < ARMOR.length; i++) current[i + 1] = player.getInventory().getItem(ARMOR[i]);
        if (Arrays.equals(current, lastSeen.get(player.getUniqueId()))) return;

        ItemStack[] copy = new ItemStack[current.length];
        for (int i = 0; i < current.length; i++) copy[i] = current[i] == null ? null : current[i].clone();
        lastSeen.put(player.getUniqueId(), copy);

        List<StatModifier> modifiers = new ArrayList<>();
        if (isVanilla(current[0])) {
            add(modifiers, StatModifier.flat(DetailStat.ATTACK,
                    baseValue(current[0].getType(), EquipmentSlot.HAND, Attribute.ATTACK_DAMAGE) * settings.weaponAttack));
            add(modifiers, StatModifier.percent(DetailStat.ATTACK,
                    current[0].getEnchantmentLevel(Enchantment.SHARPNESS) * settings.sharpnessPercent));
        }
        for (int i = 0; i < ARMOR.length; i++) {
            ItemStack item = current[i + 1];
            if (!isVanilla(item)) continue;
            add(modifiers, StatModifier.flat(DetailStat.DEFENSE,
                    baseValue(item.getType(), ARMOR[i], Attribute.ARMOR) * settings.armorDefense));
            add(modifiers, StatModifier.percent(DetailStat.DEFENSE,
                    item.getEnchantmentLevel(Enchantment.PROTECTION) * settings.protectionPercent));
        }
        service.setSource(player, SOURCE, modifiers);
    }

    public void forget(Player player) {
        lastSeen.remove(player.getUniqueId());
    }

    /** 활과 쇠뇌는 쏠 때만 공격력이 붙는다. 들고 때릴 때는 맨손과 같다. */
    public List<StatModifier> bowModifiers(ItemStack bow) {
        List<StatModifier> modifiers = new ArrayList<>();
        if (!isVanilla(bow)) return modifiers;
        add(modifiers, StatModifier.flat(DetailStat.ATTACK,
                bow.getType() == Material.CROSSBOW ? settings.crossbowAttack : settings.bowAttack));
        add(modifiers, StatModifier.percent(DetailStat.ATTACK, bow.getEnchantmentLevel(Enchantment.POWER) * settings.powerPercent));
        return modifiers;
    }

    private boolean isVanilla(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        return !item.hasItemMeta() || !item.getItemMeta().getPersistentDataContainer().getKeys().contains(settings.rpgItemKey);
    }

    /** 아이템 종류의 기본 수치만 본다. UtilityCore가 아이템에 직접 붙인 속성은 세지 않는다. */
    private static double baseValue(Material type, EquipmentSlot slot, Attribute attribute) {
        double total = 0;
        for (AttributeModifier modifier : type.getDefaultAttributeModifiers(slot).get(attribute)) {
            if (modifier.getOperation() == AttributeModifier.Operation.ADD_NUMBER) total += modifier.getAmount();
        }
        return total;
    }

    private static void add(List<StatModifier> modifiers, StatModifier modifier) {
        if (modifier.amount() != 0) modifiers.add(modifier);
    }
}
