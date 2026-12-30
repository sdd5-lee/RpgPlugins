package org.rpg.rpgItem.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgCore.file.FileSaver;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.ContentLoader;
import org.rpg.rpgItem.content.EditSource;
import org.rpg.rpgItem.content.EquipSlot;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.Yaml;
import org.rpg.rpgItem.item.ItemFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * custom-equipment.yml. 게임에서 장비를 만들고 고친다. 고칠 때마다 저장하고 바로 적용한다.
 * equipment 폴더의 장비를 고치면 파일은 그대로 두고 고친 값을 여기에 통째로 저장한다.
 */
public final class EquipmentEditor {

    /** 장비에서 직접 만든 능력의 이름은 "장비 이름 + 이 글자 + 번호"다. */
    private static final String OWN_EFFECT = "-ability-";

    private final Path file;
    private final FileSaver saver;
    private final ItemFactory items;
    private final Supplier<Content> content;
    private final BiConsumer<Content, String> apply;
    /** 읽지 못한 장비도 그대로 들어 있어서, 저장해도 사라지지 않는다. */
    private YamlConfiguration yaml = new YamlConfiguration();

    /** @param apply 새 내용과 바뀐 장비의 이름을 받아 서버에 적용한다 */
    public EquipmentEditor(Path file, FileSaver saver, ItemFactory items, Supplier<Content> content, BiConsumer<Content, String> apply) {
        this.file = file;
        this.saver = saver;
        this.items = items;
        this.content = content;
        this.apply = apply;
    }

    /** 파일이 깨졌으면 예외를 던지고 지금 내용을 그대로 둔다. */
    public void load() throws IOException, InvalidConfigurationException {
        YamlConfiguration next = new YamlConfiguration();
        next.loadFromString(saver.read(file));
        yaml = next;
    }

    /** 게임에서 만들거나 고친 장비의 설정. 직접 바꾸지 않는다. */
    public ConfigurationSection edited() {
        return yaml;
    }

    /** @throws IllegalArgumentException 없는 장비면 */
    public ItemDef.Equipment get(String id) {
        if (content.get().item(id) instanceof ItemDef.Equipment def) return def;
        throw new IllegalArgumentException("없는 장비입니다: " + id);
    }

    /**
     * 지금 설정. 직접 바꾸지 않는다.
     *
     * @throws IllegalArgumentException 없는 장비면
     */
    ConfigurationSection source(String id) {
        return content.get().editing().equipment().get(get(id).id());
    }

    /** effects.yml에 있는 능력의 설정. 없으면 null. */
    public ConfigurationSection preset(String effectId) {
        return content.get().editing().effects().get(effectId);
    }

    /** 게임에서 만들거나 고친 장비인지. */
    public boolean isEdited(String id) {
        return yaml.contains(id);
    }

    /** 지우면 equipment 폴더의 값으로 돌아가는지. 아니면 장비가 없어진다. */
    public boolean hasFile(String id) {
        return content.get().editing().files().containsKey(id);
    }

    /**
     * 설정을 바꾸고 저장한다.
     *
     * @throws IllegalArgumentException 없는 장비거나 바꾼 값이 규칙에 맞지 않으면. 이때는 아무것도 바뀌지 않는다
     */
    public void change(String id, Consumer<ConfigurationSection> change) {
        ConfigurationSection draft = Yaml.copy(source(id));
        change.accept(draft);
        store(id, draft);
    }

    private void store(String id, ConfigurationSection draft) {
        Content now = content.get();
        ItemDef.Equipment equipment = now.editing().parser().parse(id, draft);
        yaml.set(id, null);
        Yaml.copyInto(draft, yaml.createSection(id));
        saver.write(file, yaml.saveToString());
        apply.accept(now.withEquipment(id, equipment, draft), id);
    }

    /**
     * 아이템의 모양과 이름으로 새 장비를 만든다. 부위와 무기 종류는 모양을 보고 고른다.
     *
     * @throws IllegalArgumentException 쓸 수 없는 이름이거나 이미 있으면
     */
    public void create(String id, ItemStack look) {
        checkNew(id);
        ConfigurationSection draft = new YamlConfiguration();
        ItemMeta meta = look.getItemMeta();
        ItemDef def = items.def(look);
        String name = def != null ? def.name() : meta != null && meta.hasDisplayName() ? meta.getDisplayName() : id;
        draft.set("name", name.replace('§', '&'));
        draft.set("grade", Grade.COMMON.id());
        draft.set("level", 1);
        setLook(draft, look);
        EquipSlot slot = look.getType() == Material.SHIELD ? EquipSlot.MAINHAND : EquipSlot.of(look.getType().getEquipmentSlot());
        setSlot(draft, slot);
        if (slot == EquipSlot.MAINHAND || slot == EquipSlot.OFFHAND) {
            // 우리 무기는 바탕이 모두 막대기라서 모양으로 알 수 없다
            boolean own = def instanceof ItemDef.Equipment equipment && equipment.weaponType() != null;
            draft.set("weapon-type", own ? ((ItemDef.Equipment) def).weaponType().id() : guessWeaponType(look.getType()));
        }
        store(id, draft);
    }

    /** @throws IllegalArgumentException 없는 장비거나 새 이름을 쓸 수 없으면 */
    public void copy(String from, String to) {
        ConfigurationSection draft = Yaml.copy(source(from));
        checkNew(to);
        // 이 장비에서 만든 능력은 이름을 새로 붙여야 두 장비의 재사용 대기가 섞이지 않는다
        List<Object> effects = new ArrayList<>();
        for (Object raw : draft.getList("effects", List.of())) {
            if (raw instanceof Map<?, ?> own && String.valueOf(own.get("id")).startsWith(from + OWN_EFFECT)) {
                Map<Object, Object> renamed = new LinkedHashMap<>(own);
                renamed.put("id", to + String.valueOf(own.get("id")).substring(from.length()));
                effects.add(renamed);
            } else {
                effects.add(raw);
            }
        }
        draft.set("effects", effects);
        store(to, draft);
    }

    /** 이 장비에서 새로 만드는 능력의 이름. */
    public static String newEffectId(ItemDef.Equipment equipment) {
        for (int number = 1; ; number++) {
            String id = equipment.id() + OWN_EFFECT + number;
            if (equipment.effects().stream().noneMatch(effect -> effect.id().equals(id))) return id;
        }
    }

    private void checkNew(String id) {
        if (!ContentLoader.isValidId(id)) throw new IllegalArgumentException("이름에는 영어 소문자, 숫자, -, _만 쓸 수 있습니다. 보이는 이름은 편집 창에서 한글로 정합니다.");
        if (content.get().item(id) != null || yaml.contains(id)) throw new IllegalArgumentException("이미 있는 이름입니다: " + id);
    }

    public static void setLook(ConfigurationSection draft, ItemStack look) {
        ItemMeta meta = look.getItemMeta();
        draft.set("material", look.getType().name());
        draft.set("model", meta != null && meta.hasItemModel() ? meta.getItemModel().toString() : null);
    }

    /** 부위를 바꾸고, 새 부위에 맞게 무기 종류를 넣거나 뺀다. */
    public void setSlot(ConfigurationSection draft, EquipSlot slot) {
        draft.set("slot", slot.id());
        if (slot != EquipSlot.MAINHAND && slot != EquipSlot.OFFHAND) draft.set("weapon-type", null);
        else if (slot == EquipSlot.MAINHAND && !draft.contains("weapon-type")) draft.set("weapon-type", firstWeaponType());
    }

    private String firstWeaponType() {
        Set<String> types = content.get().weaponTypes().keySet();
        if (types.isEmpty()) throw new IllegalArgumentException("config.yml에 무기 종류가 없습니다");
        return types.iterator().next();
    }

    private String guessWeaponType(Material material) {
        String name = material.name();
        String guess = name.endsWith("_SWORD") ? "sword" : name.endsWith("_AXE") ? "axe" : name.endsWith("_SPEAR") ? "spear"
                : name.endsWith("BOW") ? "bow" : name.endsWith("_ROD") || material == Material.STICK ? "staff"
                : material == Material.MACE ? "mace" : material == Material.SHIELD ? "shield" : "";
        return content.get().weaponTypes().containsKey(guess) ? guess : firstWeaponType();
    }

    /**
     * 게임에서 만든 장비는 지우고, equipment 폴더의 장비는 파일의 값으로 되돌린다.
     *
     * @throws IllegalArgumentException 파일의 값이 잘못돼서 되돌릴 수 없으면
     */
    public void remove(String id) {
        Content now = content.get();
        ConfigurationSection original = now.editing().files().get(id);
        ItemDef.Equipment equipment = original == null ? null : now.editing().parser().parse(id, original);
        yaml.set(id, null);
        saver.write(file, yaml.saveToString());
        apply.accept(now.withEquipment(id, equipment, original), id);
    }
}
