package org.rpg.rpgItem.item;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.rpg.rpgCore.api.ItemFrames;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.OptionDef;
import org.rpg.rpgItem.content.WeaponType;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/** 아이템을 만들고 읽는다. 구분은 이름이 아니라 PDC 키로 한다. */
public final class ItemFactory {

    /** RpgStat의 vanilla.rpg-item-key와 같아야 한다. */
    private static final NamespacedKey ID = new NamespacedKey("rpgitem", "id");
    private static final NamespacedKey OPTIONS = new NamespacedKey("rpgitem", "options");
    private static final NamespacedKey RUNES = new NamespacedKey("rpgitem", "runes");
    /** 거래할 수 없게 묶은 장비. */
    private static final NamespacedKey BOUND = new NamespacedKey("rpgitem", "bound");
    /** 설명에서 RpgItem이 쓴 줄 수. 그 아래에는 UtilityCore가 쓴 인챈트 설명이 있다. */
    private static final NamespacedKey LORE_LINES = new NamespacedKey("rpgitem", "lore_lines");
    private static final NamespacedKey TEXT_HASH = new NamespacedKey("rpgitem", "text_hash");
    /** 바탕 아이템이 모두 같아서, UtilityCore가 활과 방패를 이 글자로 알아본다. */
    private static final NamespacedKey WEAPON_TYPE = new NamespacedKey("rpgitem", "weapon_type");
    private static final NamespacedKey ATTACK_SPEED = new NamespacedKey("rpgitem", "attack_speed");

    private static final int STACK = 64;
    private static final double PLAYER_ATTACK_SPEED = 4;

    private final Supplier<Content> content;

    public ItemFactory(Supplier<Content> content) {
        this.content = content;
    }

    // ---- 만들기 ----

    /** 장비는 하나마다 옵션을 새로 뽑는다. 없는 이름이면 빈 목록. */
    public List<ItemStack> create(String id, int amount) {
        ItemDef def = content.get().item(id);
        List<ItemStack> items = new ArrayList<>();
        if (def instanceof ItemDef.Equipment equipment) {
            for (int i = 0; i < amount; i++) items.add(roll(equipment));
        } else if (def != null) {
            ItemStack single = sample(def);
            for (int left = amount; left > 0; left -= single.getMaxStackSize()) {
                ItemStack stack = single.clone();
                stack.setAmount(Math.min(left, single.getMaxStackSize()));
                items.add(stack);
            }
        }
        return items;
    }

    private ItemStack roll(ItemDef.Equipment def) {
        Map<String, Double> options = OptionRoller.roll(content.get().optionsFor(def.traitSlot(), def.grade()),
                content.get().rule(def.grade()).options(), ThreadLocalRandom.current());
        return build(def, new ItemData(options, List.of()));
    }

    /** 옵션을 뽑지 않은 견본. 화면에 보여 줄 때 쓴다. */
    public ItemStack sample(ItemDef def) {
        return build(def, new ItemData(Map.of(), List.of()));
    }

    private ItemStack build(ItemDef def, ItemData data) {
        ItemStack item;
        if (def instanceof ItemDef.MaterialItem material && material.custom() != null) {
            item = material.custom().clone();
            item.setAmount(1);
            mark(item, def.id());
            return item;
        }
        item = new ItemStack(switch (def) {
            case ItemDef.Equipment equipment -> equipment.material();
            case ItemDef.MaterialItem material -> material.material();
            case ItemDef.Rune rune -> rune.material();
        });
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(ID, PersistentDataType.STRING, def.id());
        // 내구도가 있는 아이템은 겹칠 수 없다
        if (item.getType().getMaxDurability() == 0) meta.setMaxStackSize(STACK);
        if (def instanceof ItemDef.Equipment equipment) {
            write(meta, data);
            applyEquipment(item, meta, equipment);
        }
        writeText(meta, def, data);
        item.setItemMeta(meta);
        if (def instanceof ItemDef.Equipment equipment && equipment.weaponType() != null) WeaponBase.apply(item, equipment.weaponType());
        return item;
    }

    private static void applyEquipment(ItemStack item, ItemMeta meta, ItemDef.Equipment def) {
        removeOwnAttributes(meta);
        meta.setMaxStackSize(1);
        meta.setUnbreakable(true); // 강화와 수리가 없으므로 닳아서 없어지지 않게 한다
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        WeaponType type = def.weaponType();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (type == null || !WeaponBase.sweeps(type)) pdc.remove(RpgStatApi.SWEEP_KEY);
        else pdc.set(RpgStatApi.SWEEP_KEY, PersistentDataType.BOOLEAN, true);
        if (type == null) {
            pdc.remove(RpgStatApi.DAMAGE_KIND_KEY);
            pdc.remove(WEAPON_TYPE);
            // 방어력 표시(HUD)가 비지 않게 바닐라 속성을 남긴다. 피해 계산에는 RpgStat이 쓰지 않는다
            item.getType().getDefaultAttributeModifiers(def.slot().bukkit()).forEach(meta::addAttributeModifier);
            return;
        }
        pdc.set(RpgStatApi.DAMAGE_KIND_KEY, PersistentDataType.STRING, type.kind().id());
        pdc.set(WEAPON_TYPE, PersistentDataType.STRING, type.id());
        if (type.attackSpeed() > 0) {
            // 속성을 하나라도 적으면 바탕 아이템의 공격력과 공격 속도는 사라진다. 공격력은 RpgStat이 계산한다
            meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(ATTACK_SPEED,
                    type.attackSpeed() - PLAYER_ATTACK_SPEED, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        }
    }

    /** 다시 붙이기 전에 전에 붙인 속성을 뺀다. 인챈트처럼 다른 플러그인이 붙인 속성은 남긴다. */
    private static void removeOwnAttributes(ItemMeta meta) {
        if (!meta.hasAttributeModifiers()) return;
        for (var entry : List.copyOf(meta.getAttributeModifiers().entries())) {
            String namespace = entry.getValue().getKey().getNamespace();
            if (namespace.equals(ATTACK_SPEED.getNamespace()) || namespace.equals(NamespacedKey.MINECRAFT)) {
                meta.removeAttributeModifier(entry.getKey(), entry.getValue());
            }
        }
    }

    /** 게임에서 등록한 재료에 이름을 새긴다. 겉모습은 그대로 둔다. */
    public static void mark(ItemStack item, String id) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(ID, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
    }

    // ---- 읽기 ----

    /** RpgItem 아이템이 아니면 null. 설정에서 지운 아이템도 이름은 돌려준다. */
    public String id(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(ID, PersistentDataType.STRING);
    }

    /** RpgItem 아이템이 아니거나 설정에 없으면 null. */
    public ItemDef def(ItemStack item) {
        return content.get().item(id(item));
    }

    /** RPG 장비가 아니면 null. */
    public ItemDef.Equipment equipment(ItemStack item) {
        return def(item) instanceof ItemDef.Equipment equipment ? equipment : null;
    }

    public boolean isBound(ItemStack item) {
        return id(item) != null && isBound(item.getItemMeta());
    }

    private static boolean isBound(ItemMeta meta) {
        return meta.getPersistentDataContainer().has(BOUND, PersistentDataType.BOOLEAN);
    }

    public ItemData data(ItemStack item) {
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        return ItemData.parse(pdc.get(OPTIONS, PersistentDataType.STRING), pdc.get(RUNES, PersistentDataType.STRING));
    }

    /** 기본 스탯과 랜덤 옵션. 룬의 인챈트는 UtilityCore가 따로 등록한다. */
    public List<StatModifier> modifiers(ItemStack item, ItemDef.Equipment def) {
        Content current = content.get();
        ItemData data = data(item);
        List<StatModifier> modifiers = new ArrayList<>(def.stats());
        data.options().forEach((id, roll) -> {
            OptionDef option = current.options().get(id);
            if (option != null) modifiers.add(ItemText.optionModifier(current, def, option, roll));
        });
        return modifiers;
    }

    // ---- 고치기 ----

    /** 거래할 수 없게 묶는다. 설정이 아니라 아이템 하나에 남으므로, 이름이 같은 다른 장비는 그대로 거래할 수 있다. */
    public void bind(ItemStack item) {
        ItemDef.Equipment def = equipment(item);
        if (def == null) return;
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(BOUND, PersistentDataType.BOOLEAN, true);
        writeText(meta, def, data(item));
        item.setItemMeta(meta);
    }

    public void setRunes(ItemStack item, List<String> runes) {
        ItemDef def = def(item);
        ItemData data = new ItemData(data(item).options(), List.copyOf(runes));
        ItemMeta meta = item.getItemMeta();
        write(meta, data);
        writeText(meta, def, data);
        item.setItemMeta(meta);
    }

    /** 설명, 모양, 무기 종류가 지금 설정과 다르면 맞추고 true. */
    public boolean refresh(ItemStack item) {
        ItemDef.Equipment def = equipment(item);
        if (def == null) return false;
        ItemData data = data(item);
        if (!writeText(item.getItemMeta(), def, data)) return false;
        item.setType(def.material());
        ItemMeta meta = item.getItemMeta();
        applyEquipment(item, meta, def);
        writeText(meta, def, data);
        item.setItemMeta(meta);
        if (def.weaponType() != null) WeaponBase.apply(item, def.weaponType());
        return true;
    }

    private static void write(ItemMeta meta, ItemData data) {
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(OPTIONS, PersistentDataType.STRING, data.optionText());
        pdc.set(RUNES, PersistentDataType.STRING, data.runeText());
    }

    private boolean writeText(ItemMeta meta, ItemDef def, ItemData data) {
        Look look = Look.of(def);
        String name = ItemText.name(content.get(), def);
        List<String> lines = ItemText.lore(content.get(), def, data);
        if (isBound(meta)) lines.addFirst("§c거래 불가 §7· 팔거나 버릴 수 없음");
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        // 재료와 룬은 전에 받은 것을 고쳐 쓰지 않는다. 이 값이 달라지면 서로 겹쳐지지 않으므로, 장비에만 있는 그림의 이름은 장비에만 더한다
        int hash = Objects.hash(name, lines, look);
        String picture = def instanceof ItemDef.Equipment ? "rpgitem:" + def.id() : null;
        if (picture != null) hash = 31 * hash + picture.hashCode();
        Integer written = pdc.get(TEXT_HASH, PersistentDataType.INTEGER);
        if (written != null && written == hash) return false;

        List<String> old = meta.hasLore() ? meta.getLore() : List.of();
        int own = Math.min(old.size(), pdc.getOrDefault(LORE_LINES, PersistentDataType.INTEGER, 0));
        List<String> lore = new ArrayList<>(lines);
        lore.addAll(old.subList(own, old.size()));
        meta.setDisplayName(name);
        meta.setLore(lore);
        pdc.set(LORE_LINES, PersistentDataType.INTEGER, lines.size());
        pdc.set(TEXT_HASH, PersistentDataType.INTEGER, hash);
        meta.setItemModel(look.model() == null ? null : NamespacedKey.fromString(look.model()));
        if (picture != null) {
            // 리소스팩이 장비마다 다른 그림을 고르는 이름. 팩이 없거나 그림이 없으면 바탕 아이템의 모양이 그대로 보인다.
            // 그래서 item_model과 달리 언제나 적어도 된다
            CustomModelDataComponent component = meta.getCustomModelDataComponent();
            component.setStrings(List.of(picture));
            meta.setCustomModelDataComponent(component);
        }
        meta.setTooltipStyle(look.frame() == null ? null : NamespacedKey.fromString(look.frame()));
        meta.setEnchantmentGlintOverride(look.glow() ? true : null);
        return true;
    }

    /**
     * @param base  장비의 모양, 부위, 무기 종류. 서버를 다시 켜도 같은 값이 나오도록 글자로 만든다.
     *              무기에 붙이는 기능을 바꾸면 끝의 숫자를 올린다. 그래야 유저가 이미 가진 무기도 바뀐다
     * @param frame 설명창의 테두리. 재료와 룬은 테두리가 다르면 서로 겹쳐지지 않으므로 넣지 않는다
     *              같은 까닭으로 칸을 더하거나 빼지 않는다. 해시가 달라진다
     */
    private record Look(String model, boolean glow, String base, String frame) {
        static Look of(ItemDef def) {
            return switch (def) {
                case ItemDef.Equipment equipment -> new Look(equipment.model(), equipment.glow(),
                        equipment.material().name() + " " + equipment.slot().id() + " " + equipment.weaponType()
                                + (equipment.weaponType() == null ? "" : " 1"),
                        ItemFrames.isEnabled() ? "rpghud:" + equipment.grade().id() : null);
                case ItemDef.MaterialItem material -> new Look(material.model(), material.glow(), "", null);
                case ItemDef.Rune rune -> new Look(rune.model(), rune.glow(), "", null);
            };
        }
    }
}
