package org.rpg.rpgStat.listener;

import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgStatApi;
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
    /** 마지막으로 환산한 때의 설정. */
    private Settings settings;
    private final Map<UUID, ItemStack[]> lastSeen = new HashMap<>();

    public VanillaEquipment(StatService service) {
        this.service = service;
        this.settings = service.settings();
    }

    /** 장비가 바뀌었을 때만 다시 계산한다. */
    public void refresh(Player player) {
        if (settings != service.settings()) {
            settings = service.settings();
            lastSeen.clear();
        }
        ItemStack[] current = new ItemStack[ARMOR.length + 1];
        current[0] = player.getInventory().getItemInMainHand();
        for (int i = 0; i < ARMOR.length; i++) current[i + 1] = player.getInventory().getItem(ARMOR[i]);
        if (Arrays.equals(current, lastSeen.get(player.getUniqueId()))) return;

        ItemStack[] copy = new ItemStack[current.length];
        for (int i = 0; i < current.length; i++) copy[i] = current[i] == null ? null : current[i].clone();
        lastSeen.put(player.getUniqueId(), copy);

        List<StatModifier> modifiers = new ArrayList<>();
        if (isVanilla(current[0])) {
            DetailStat attack = attackKind(current[0]).attack();
            add(modifiers, StatModifier.flat(attack,
                    baseValue(current[0].getType(), EquipmentSlot.HAND, Attribute.ATTACK_DAMAGE) * settings.weaponAttack));
            add(modifiers, StatModifier.percent(attack,
                    current[0].getEnchantmentLevel(Enchantment.SHARPNESS) * settings.sharpnessPercent));
        }
        for (int i = 0; i < ARMOR.length; i++) {
            ItemStack item = current[i + 1];
            if (!isVanilla(item)) continue;
            double armor = baseValue(item.getType(), ARMOR[i], Attribute.ARMOR) * settings.armorDefense;
            double protection = item.getEnchantmentLevel(Enchantment.PROTECTION) * settings.protectionPercent;
            for (DetailStat defense : new DetailStat[]{DetailStat.DEFENSE, DetailStat.MAGIC_DEFENSE}) {
                add(modifiers, StatModifier.flat(defense, armor));
                add(modifiers, StatModifier.percent(defense, protection));
            }
        }
        service.setSource(player, SOURCE, modifiers);
    }

    public void forget(Player player) {
        lastSeen.remove(player.getUniqueId());
    }

    /** 이 무기로 때린 기본 공격의 종류. RPG 무기는 아이템에 적힌 값, 바닐라 무기는 설정을 따른다. */
    public DamageKind attackKind(ItemStack weapon) {
        if (weapon == null || weapon.getType().isAir()) return DamageKind.PHYSICAL;
        if (weapon.hasItemMeta()) {
            DamageKind written = DamageKind.find(weapon.getItemMeta().getPersistentDataContainer()
                    .get(RpgStatApi.DAMAGE_KIND_KEY, PersistentDataType.STRING));
            if (written != null) return written;
        }
        return isVanilla(weapon) && settings.magicWeapons.contains(weapon.getType()) ? DamageKind.MAGIC : DamageKind.PHYSICAL;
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
