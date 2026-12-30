package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.EquipSlot;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.WeaponType;
import org.rpg.rpgItem.edit.EquipmentEditor;
import org.rpg.rpgItem.item.ItemText;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 장비 편집의 첫 창. */
final class EquipmentEditMenu extends EquipmentMenu {

    private static final int PREVIEW_SLOT = 4;
    private static final int NAME_SLOT = 19;
    private static final int LORE_SLOT = 20;
    private static final int LOOK_SLOT = 21;
    private static final int GLOW_SLOT = 22;
    private static final int GRADE_SLOT = 23;
    private static final int PLACE_SLOT = 24;
    private static final int TYPE_SLOT = 25;
    private static final int LEVEL_SLOT = 29;
    private static final int REQUIRED_SLOT = 30;
    private static final int STATS_SLOT = 32;
    private static final int ABILITIES_SLOT = 33;
    private static final int HELP_SLOT = 49;
    private static final int DELETE_SLOT = 53;
    private static final int MAX_LEVEL = 1000;
    private static final String NOTHING = "없음";

    EquipmentEditMenu(Menus menus, String id) {
        super(menus, id, "§8장비: " + id);
    }

    @Override
    void draw(Player player, ItemDef.Equipment def) {
        Content content = menus.content().get();
        set(PREVIEW_SLOT, Icons.with(menus.items().sample(def), List.of("§e클릭하면 하나 받습니다.")));

        set(NAME_SLOT, button(Material.NAME_TAG, "§f이름: " + def.name(), List.of("§7클릭하면 채팅으로 입력합니다.", "§7&로 색을 넣을 수 있습니다.")));
        List<String> lore = new ArrayList<>();
        def.lore().forEach(line -> lore.add("§7" + line));
        lore.add("§8클릭하면 채팅으로 입력합니다. 줄은 | 로 나눕니다.");
        set(LORE_SLOT, button(Material.WRITABLE_BOOK, "§f설명", lore));
        List<String> look = new ArrayList<>(List.of("§7아래 인벤토리의 아이템을 클릭하면", "§7그 아이템의 모양으로 바뀝니다."));
        if (def.weaponType() != null) look.set(1, "§7그 아이템의 모델로 보입니다. 무기의 바탕은 모두 막대기입니다.");
        if (def.model() != null) look.add("§7모델: " + def.model());
        if (isArmor(def.slot()) && def.material().getEquipmentSlot() != def.slot().bukkit()) look.add("§c이 모양은 " + def.slot().displayName() + " 칸에 입을 수 없습니다.");
        set(LOOK_SLOT, button(def.material(), "§f모양: " + def.material().getKey().getKey(), look));
        set(GLOW_SLOT, button(def.glow() ? Material.GLOWSTONE_DUST : Material.GUNPOWDER, "§f반짝임: " + (def.glow() ? "§a켜짐" : "§7꺼짐"), List.of()));
        set(GRADE_SLOT, button(Material.AMETHYST_SHARD, "§f등급: " + content.rule(def.grade()).color() + content.rule(def.grade()).name(), cycleHelp()));
        set(PLACE_SLOT, button(Material.ARMOR_STAND, "§f부위: " + def.slot().displayName(), cycleHelp()));
        set(TYPE_SLOT, button(Material.IRON_SWORD, "§f무기 종류: " + (def.weaponType() == null ? "없음" : def.weaponType().name()),
                isArmor(def.slot()) ? List.of("§7방어구에는 없습니다.") : cycleHelp()));

        set(LEVEL_SLOT, button(Material.EXPERIENCE_BOTTLE, "§f아이템 레벨: " + def.level(),
                List.of("§7랜덤 옵션의 수치와 분해 보상을 정합니다.", STEP_HELP, TYPE_HELP)));
        set(REQUIRED_SLOT, button(Material.IRON_DOOR, "§f필요 레벨: " + def.requiredLevel(), List.of(STEP_HELP, TYPE_HELP)));
        List<String> stats = new ArrayList<>();
        def.stats().forEach(modifier -> stats.add("§f" + ItemText.describe(modifier)));
        stats.add("§e클릭하면 고칩니다.");
        set(STATS_SLOT, button(Material.DIAMOND, "§b세부 스탯", stats));
        List<String> abilities = new ArrayList<>();
        for (EffectDef effect : def.effects()) abilities.add("§6" + effect.name());
        abilities.add("§e클릭하면 능력과 명령어를 고칩니다.");
        set(ABILITIES_SLOT, button(Material.ENCHANTED_BOOK, "§6능력 " + def.effects().size() + "개", abilities));

        set(HELP_SLOT, button(Material.BOOK, "§f바꾸면 바로 저장됩니다.",
                List.of("§7유저가 이미 가진 장비에도 적용됩니다.", "§7옵션과 룬은 그대로 남습니다.")));
        if (menus.editor().isEdited(id)) {
            set(DELETE_SLOT, menus.editor().hasFile(id)
                    ? button(Material.WATER_BUCKET, "§e처음 값으로 되돌리기", List.of("§7게임에서 고친 것을 모두 버립니다."))
                    : button(Material.LAVA_BUCKET, "§c장비 삭제", List.of()));
        }
    }

    private static List<String> cycleHelp() {
        return List.of("§7왼쪽 다음 · 오른쪽 이전");
    }

    private static boolean isArmor(EquipSlot slot) {
        return slot != EquipSlot.MAINHAND && slot != EquipSlot.OFFHAND;
    }

    @Override
    void onClick(Player player, ItemDef.Equipment def, int slot, ClickType click) {
        switch (slot) {
            case PREVIEW_SLOT -> menus.core().giveItems(player, menus.items().create(id, 1), "장비 편집");
            case NAME_SLOT -> ask(player, "보이는 이름을 입력하세요.", text -> menus.editor().change(id, draft -> draft.set("name", text)));
            case LORE_SLOT -> ask(player, "설명을 입력하세요. 줄은 | 로 나누고, 지우려면 '" + NOTHING + "'을 입력하세요.",
                    text -> menus.editor().change(id, draft -> draft.set("lore", lines(text))));
            case GLOW_SLOT -> change(player, draft -> draft.set("glow", !def.glow()));
            case GRADE_SLOT -> change(player, draft -> draft.set("grade", cycle(List.of(Grade.values()), def.grade(), click).id()));
            case PLACE_SLOT -> change(player, draft -> menus.editor().setSlot(draft, cycle(List.of(EquipSlot.values()), def.slot(), click)));
            case TYPE_SLOT -> {
                if (isArmor(def.slot())) return;
                List<WeaponType> types = List.copyOf(menus.content().get().weaponTypes().values());
                change(player, draft -> draft.set("weapon-type", cycle(types, def.weaponType(), click).id()));
            }
            case LEVEL_SLOT -> number(player, click, "아이템 레벨", def.level(), 1, 1, MAX_LEVEL,
                    value -> menus.editor().change(id, draft -> draft.set("level", (int) value)));
            case REQUIRED_SLOT -> number(player, click, "필요 레벨", def.requiredLevel(), 1, 1, MAX_LEVEL,
                    value -> menus.editor().change(id, draft -> draft.set("required-level", (int) value)));
            case STATS_SLOT -> new StatEditMenu(menus, id).open(player);
            case ABILITIES_SLOT -> new AbilityListMenu(menus, id).open(player);
            case DELETE_SLOT -> {
                if (menus.editor().isEdited(id)) confirmDelete(player);
            }
            default -> {
            }
        }
    }

    /** 설명 입력을 줄로 나눈다. */
    static List<String> lines(String text) {
        return text.equals(NOTHING) ? List.of() : Arrays.stream(text.split("\\|")).map(String::strip).toList();
    }

    @Override
    protected void onOwnClick(Player player, int slot, ClickType click) {
        ItemStack item = player.getInventory().getItem(slot);
        if (def() == null || item == null || item.getType().isAir()) return;
        change(player, draft -> EquipmentEditor.setLook(draft, item));
    }

    private void confirmDelete(Player player) {
        boolean hasFile = menus.editor().hasFile(id);
        new ConfirmMenu(plugin(), "§8" + id, hasFile ? "§e처음 값으로 되돌릴까요?" : "§c" + id + " 장비를 지울까요?",
                hasFile ? List.of("§7게임에서 고친 것을 모두 버립니다.")
                        : List.of("§7유저가 가진 것은 남지만 스탯과 능력이 없어집니다.", "§7이 장비를 만드는 제작법도 숨겨집니다."), () -> {
            attempt(player, () -> menus.editor().remove(id));
            if (!hasFile) back(player);
        }, () -> open(player)).open(player);
    }

    @Override
    void back(Player player) {
        menus.equipmentList(player);
    }
}
