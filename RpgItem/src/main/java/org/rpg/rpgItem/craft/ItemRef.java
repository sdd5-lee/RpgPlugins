package org.rpg.rpgItem.craft;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgItem.item.ItemText;

import java.util.List;

/** 레시피가 가리키는 아이템. */
public sealed interface ItemRef {

    String REGISTERED_PREFIX = "rpgitem:";
    String ANY_PREFIX = "any:";
    String VANILLA_PREFIX = "minecraft:";

    boolean matches(ItemStack item, ItemFactory items);

    /** 화면에 보여 줄 견본. */
    ItemStack icon(ItemFactory items, Content content);

    String displayName(Content content);

    /** 설정 파일의 itemId. 이름으로 나타낼 수 없는 아이템이면 null이고, 이때는 base64로 저장한다. */
    String text();

    /** RpgItem의 아이템. 이름표(PDC)로 비교하므로 설명이나 랜덤 옵션이 달라도 같은 아이템이다. */
    record Registered(String id) implements ItemRef {
        @Override
        public boolean matches(ItemStack item, ItemFactory items) {
            return id.equals(items.id(item));
        }

        @Override
        public ItemStack icon(ItemFactory items, Content content) {
            return items.sample(content.item(id));
        }

        @Override
        public String displayName(Content content) {
            return ItemText.name(content, content.item(id));
        }

        @Override
        public String text() {
            return REGISTERED_PREFIX + id;
        }
    }

    /** 등급과 무기 종류가 같은 장비 아무거나. 재료로만 쓴다. */
    record AnyWeapon(Grade grade, String weaponType) implements ItemRef {
        @Override
        public boolean matches(ItemStack item, ItemFactory items) {
            ItemDef.Equipment def = items.equipment(item);
            return def != null && def.grade() == grade && def.weaponType() != null && def.weaponType().id().equals(weaponType);
        }

        @Override
        public ItemStack icon(ItemFactory items, Content content) {
            Material material = Material.PAPER;
            for (ItemDef def : content.items().values()) {
                if (def instanceof ItemDef.Equipment equipment && equipment.weaponType() != null
                        && equipment.weaponType().id().equals(weaponType)) {
                    material = equipment.material();
                    break;
                }
            }
            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName(displayName(content));
            meta.setLore(List.of("§7등급과 종류가 같으면 어떤 장비든 됩니다."));
            item.setItemMeta(meta);
            return item;
        }

        @Override
        public String displayName(Content content) {
            return content.rule(grade).color() + content.rule(grade).name() + " " + content.weaponTypes().get(weaponType).name() + " 아무거나";
        }

        @Override
        public String text() {
            return ANY_PREFIX + grade.id() + ":" + weaponType;
        }
    }

    /** 그 밖의 아이템. 개수를 뺀 모든 것이 같아야 한다. */
    record Exact(ItemStack item) implements ItemRef {
        public Exact {
            item = item.clone();
            item.setAmount(1);
        }

        @Override
        public boolean matches(ItemStack other, ItemFactory items) {
            return item.isSimilar(other);
        }

        @Override
        public ItemStack icon(ItemFactory items, Content content) {
            return item.clone();
        }

        @Override
        public String displayName(Content content) {
            if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) return "§f" + item.getItemMeta().getDisplayName();
            return "§f" + item.getType().getKey().getKey();
        }

        @Override
        public String text() {
            return new ItemStack(item.getType()).isSimilar(item) ? VANILLA_PREFIX + item.getType().getKey().getKey() : null;
        }
    }

    static ItemRef of(ItemStack item, ItemFactory items) {
        String id = items.id(item);
        return id != null ? new Registered(id) : new Exact(item);
    }

    /** @throws IllegalArgumentException 없는 아이템이면 */
    static ItemRef parse(String text, Content content) {
        if (text.startsWith(REGISTERED_PREFIX)) {
            String id = text.substring(REGISTERED_PREFIX.length());
            if (content.item(id) == null) throw new IllegalArgumentException("없는 아이템입니다: " + text);
            return new Registered(id);
        }
        if (text.startsWith(ANY_PREFIX)) {
            String[] parts = text.split(":");
            Grade grade = parts.length == 3 ? Grade.find(parts[1]) : null;
            if (grade == null || !content.weaponTypes().containsKey(parts[2])) {
                throw new IllegalArgumentException("any:등급:무기종류 형식이 아닙니다: " + text);
            }
            return new AnyWeapon(grade, parts[2]);
        }
        Material material = Material.matchMaterial(text);
        if (material == null || !material.isItem() || material.isAir()) throw new IllegalArgumentException("없는 아이템입니다: " + text);
        return new Exact(new ItemStack(material));
    }
}
