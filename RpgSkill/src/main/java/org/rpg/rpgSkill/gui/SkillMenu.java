package org.rpg.rpgSkill.gui;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgSkill.player.DamageEstimate;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillCategory;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.ArrayList;
import java.util.List;

/** 한 분류의 스킬을 보고, 강화하고, 등록할 스킬을 고르는 창. */
public final class SkillMenu extends Menu {

    private static final int PAGE_SIZE = 36;
    private static final int PREVIOUS_SLOT = 36;
    private static final int NEXT_SLOT = 44;
    private static final int FIRST_TAB_SLOT = 39;
    private static final int FIRST_EQUIP_SLOT = 45;
    private static final int HOME_SLOT = 51;
    private static final int INFO_SLOT = 52;
    private static final int RESET_SLOT = 53;

    private final SkillService service;
    private SkillCategory tab;
    private int page;
    private List<SkillDefinition> shown = List.of();

    SkillMenu(Plugin plugin, SkillService service, SkillCategory tab) {
        super(plugin, 6, "§8스킬 목록");
        this.service = service;
        this.tab = tab;
    }

    @Override
    protected void draw(Player player) {
        List<SkillDefinition> all = new ArrayList<>(service.known(player, tab));
        all.addAll(service.upcoming(player, tab));
        int lastPage = Math.max(0, (all.size() - 1) / PAGE_SIZE);
        page = Math.clamp(page, 0, lastPage);
        shown = List.copyOf(all.subList(page * PAGE_SIZE, Math.min(all.size(), (page + 1) * PAGE_SIZE)));
        for (int i = 0; i < shown.size(); i++) set(i, icon(player, shown.get(i)));
        if (all.isEmpty()) {
            set(13, button(Material.PAPER, "§7아직 배운 스킬이 없습니다.", tab == SkillCategory.CLASS ? List.of("§7직업을 고르면 열립니다.") : List.of()));
        }
        if (page > 0) set(PREVIOUS_SLOT, button(Material.ARROW, "§f이전 쪽", List.of()));
        if (page < lastPage) set(NEXT_SLOT, button(Material.ARROW, "§f다음 쪽", List.of()));

        for (SkillCategory category : SkillCategory.values()) {
            if (category == SkillCategory.HIDDEN && service.known(player, category).isEmpty()) continue;
            Material material = category == tab ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE;
            set(FIRST_TAB_SLOT + category.ordinal(), button(material, (category == tab ? "§a" : "§7") + category.displayName() + " 스킬", List.of()));
        }
        for (int i = 0; i < SkillService.SLOTS; i++) set(FIRST_EQUIP_SLOT + i, equipIcon(player, i));
        set(HOME_SLOT, button(Material.OAK_DOOR, "§f첫 화면으로", List.of()));
        set(INFO_SLOT, pointIcon(player, service));
        set(RESET_SLOT, button(Material.TNT, "§c모두 되돌리기", List.of("§7배운 스킬은 그대로 두고", "§7찍은 포인트를 모두 돌려받습니다.")));
    }

    static ItemStack pointIcon(Player player, SkillService service) {
        return button(Material.EXPERIENCE_BOTTLE, "§e남은 스킬 포인트: §f" + service.availablePoints(player),
                List.of("§7지금까지 받은 포인트: §f" + service.totalPoints(player), "§7레벨이 오를 때마다 받습니다."));
    }

    private ItemStack icon(Player player, SkillDefinition skill) {
        int level = service.getSkillLevel(player, skill.id());
        List<String> lore = new ArrayList<>();
        lore.add("§8" + skill.category().displayName() + " · " + skill.type().displayName());
        skill.describe(Math.max(1, level)).forEach(line -> lore.add("§7" + line));
        DamageEstimate damage = service.damageOf(player, skill, Math.max(1, level));
        if (damage != null) lore.addAll(damage.lines());
        if (!skill.passive()) {
            lore.add("§7재사용 대기: §f" + SkillDefinition.format(service.cooldownOf(player, skill, Math.max(1, level))) + "초");
        }
        lore.add("");
        if (level == 0) {
            if (!skill.source().isEmpty()) lore.add("§c배우는 곳: " + skill.source());
            service.unmet(player, skill).forEach(reason -> lore.add("§c" + reason));
            return decorate(button(Material.GRAY_DYE, "§8" + skill.name(), lore), false);
        }
        skill.upcoming(level).forEach(line -> lore.add("§8" + line));
        if (!skill.passive()) lore.add("§e좌클릭: 번호에 등록");
        lore.add(level < skill.maxLevel() ? "§e우클릭: 강화 (포인트 1)" : "§a최고 레벨");
        if (level > 1) lore.add("§eQ: 1레벨 되돌리기");
        boolean equipped = false;
        for (int i = 0; i < SkillService.SLOTS; i++) equipped |= skill.equals(service.equipped(player, i));
        return decorate(button(skill.icon(), "§a" + skill.name() + " §7Lv." + level + "/" + skill.maxLevel(), lore), equipped);
    }

    private ItemStack equipIcon(Player player, int slot) {
        SkillDefinition skill = service.equipped(player, slot);
        String name = "§f" + EquipMenu.number(slot) + "번: " + (skill == null ? "§7비어 있음" : "§a" + skill.name());
        return decorate(button(skill == null ? Material.WHITE_STAINED_GLASS_PANE : skill.icon(), name,
                List.of(skill == null ? "§7위의 스킬을 좌클릭해 등록합니다." : "§e우클릭: 빼기")), false);
    }

    static ItemStack decorate(ItemStack item, boolean glint) {
        ItemMeta meta = item.getItemMeta();
        meta.addItemFlags(ItemFlag.values());
        if (glint) meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot < shown.size()) {
            onSkill(player, shown.get(slot), click);
            return;
        } else if (slot == PREVIOUS_SLOT) {
            page--;
        } else if (slot == NEXT_SLOT) {
            page++;
        } else if (slot >= FIRST_TAB_SLOT && slot < FIRST_TAB_SLOT + SkillCategory.values().length) {
            SkillCategory next = SkillCategory.values()[slot - FIRST_TAB_SLOT];
            if (next == SkillCategory.HIDDEN && service.known(player, next).isEmpty()) return;
            tab = next;
            page = 0;
        } else if (slot >= FIRST_EQUIP_SLOT && slot < FIRST_EQUIP_SLOT + SkillService.SLOTS) {
            if (!click.isRightClick()) return;
            report(player, service.equip(player, slot - FIRST_EQUIP_SLOT, null));
        } else if (slot == HOME_SLOT) {
            new SkillHomeMenu(plugin(), service).open(player);
            return;
        } else if (slot == RESET_SLOT) {
            confirmReset(player);
            return;
        } else {
            return;
        }
        refresh(player);
    }

    private void onSkill(Player player, SkillDefinition skill, ClickType click) {
        if (click == ClickType.DROP) {
            report(player, service.downgrade(player, skill));
        } else if (click.isRightClick()) {
            report(player, service.upgrade(player, skill));
        } else if (click.isLeftClick()) {
            String problem = service.equipProblem(player, skill);
            report(player, problem);
            if (problem == null) {
                new EquipMenu(plugin(), service, skill, () -> open(player)).open(player);
                return;
            }
        }
        refresh(player);
    }

    private void confirmReset(Player player) {
        String problem = service.respecProblem(player);
        if (problem != null) {
            report(player, problem);
            return;
        }
        new ConfirmMenu(plugin(), "§8스킬 포인트 되돌리기", "§c모두 되돌릴까요?", List.of("§7배운 스킬과 등록한 번호는 그대로입니다."), () -> {
            // 창을 열어 둔 사이에 전투가 시작되거나 마을을 벗어났을 수 있다
            String late = service.respecProblem(player);
            if (late == null) service.resetPoints(player);
            else report(player, late);
            open(player);
        }, () -> open(player)).open(player);
    }

    static void report(Player player, String problem) {
        if (problem == null) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.4f);
            return;
        }
        player.sendMessage("§c[스킬] " + problem);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
    }
}
