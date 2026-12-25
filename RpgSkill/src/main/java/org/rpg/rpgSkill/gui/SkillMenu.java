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
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillCategory;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.ArrayList;
import java.util.List;

/** 스킬을 보고, 장착하고, 강화하는 창. */
public final class SkillMenu extends Menu {

    private static final int PAGE_SIZE = 36;
    private static final int PREVIOUS_SLOT = 36;
    private static final int NEXT_SLOT = 44;
    private static final int FIRST_TAB_SLOT = 39;
    private static final int FIRST_EQUIP_SLOT = 45;
    private static final int INFO_SLOT = 52;
    private static final int RESET_SLOT = 53;

    private final SkillService service;
    private SkillCategory tab = SkillCategory.CLASS;
    private int page;
    /** 장착할 칸. 고르지 않았으면 -1. */
    private int chosen = -1;
    private List<SkillDefinition> shown = List.of();

    public SkillMenu(Plugin plugin, SkillService service) {
        super(plugin, 6, "§8스킬");
        this.service = service;
    }

    /** 얻지 않은 히든 스킬은 있다는 것도 보여 주지 않는다. 다른 직업의 스킬은 숨기고, 다음 단계의 스킬은 보여 준다. */
    private List<SkillDefinition> listOf(Player player, SkillCategory category) {
        List<SkillDefinition> known = new ArrayList<>();
        List<SkillDefinition> locked = new ArrayList<>();
        for (SkillDefinition skill : service.registry().all()) {
            if (skill.category() != category) continue;
            if (service.hasSkill(player, skill.id())) known.add(skill);
            else if (category == SkillCategory.COMMON) locked.add(skill);
            else if (category == SkillCategory.CLASS && service.isWithinReach(player, skill)) locked.add(skill);
        }
        known.addAll(locked);
        return known;
    }

    @Override
    protected void draw(Player player) {
        List<SkillDefinition> all = listOf(player, tab);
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
            if (category == SkillCategory.HIDDEN && listOf(player, category).isEmpty()) continue;
            Material material = category == tab ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE;
            set(FIRST_TAB_SLOT + category.ordinal(), button(material, (category == tab ? "§a" : "§7") + category.displayName() + " 스킬", List.of()));
        }
        for (int i = 0; i < SkillService.SLOTS; i++) set(FIRST_EQUIP_SLOT + i, equipIcon(player, i));
        set(INFO_SLOT, button(Material.EXPERIENCE_BOTTLE, "§e남은 스킬 포인트: §f" + service.availablePoints(player),
                List.of("§7지금까지 받은 포인트: §f" + service.totalPoints(player), "§7레벨이 오를 때마다 받습니다.")));
        set(RESET_SLOT, button(Material.TNT, "§c모두 되돌리기", List.of("§7배운 스킬은 그대로 두고", "§7찍은 포인트를 모두 돌려받습니다.")));
    }

    private ItemStack icon(Player player, SkillDefinition skill) {
        int level = service.getSkillLevel(player, skill.id());
        List<String> lore = new ArrayList<>();
        lore.add("§8" + skill.category().displayName() + " · " + skill.type().displayName());
        skill.describe(Math.max(1, level)).forEach(line -> lore.add("§7" + line));
        if (!skill.passive()) {
            lore.add("§7재사용 대기: §f" + SkillDefinition.format(service.cooldownOf(player, skill, Math.max(1, level))) + "초");
        }
        lore.add("");
        if (level == 0) {
            if (!skill.source().isEmpty()) lore.add("§c배우는 곳: " + skill.source());
            service.unmet(player, skill).forEach(reason -> lore.add("§c" + reason));
            return decorate(button(Material.GRAY_DYE, "§8" + skill.name(), lore), false);
        }
        if (level < skill.maxLevel()) {
            List<String> now = skill.describe(level);
            List<String> next = skill.describe(level + 1);
            for (int i = 0; i < next.size(); i++) {
                if (!next.get(i).equals(now.get(i))) lore.add("§8다음 레벨: " + next.get(i));
            }
        }
        if (!skill.passive()) lore.add("§e좌클릭: 장착");
        lore.add(level < skill.maxLevel() ? "§e우클릭: 강화 (포인트 1)" : "§a최고 레벨");
        if (level > 1) lore.add("§eQ: 1레벨 되돌리기");
        boolean equipped = false;
        for (int i = 0; i < SkillService.SLOTS; i++) equipped |= skill.equals(service.equipped(player, i));
        return decorate(button(skill.icon(), "§a" + skill.name() + " §7Lv." + level + "/" + skill.maxLevel(), lore), equipped);
    }

    private ItemStack equipIcon(Player player, int slot) {
        SkillDefinition skill = service.equipped(player, slot);
        List<String> lore = new ArrayList<>(List.of("§e좌클릭: 이 칸 고르기"));
        if (skill != null) lore.add("§e우클릭: 빼기");
        if (slot == chosen) lore.add("§a장착할 스킬을 누르세요.");
        String name = "§f" + (slot + 3) + "번: " + (skill == null ? "§7비어 있음" : "§a" + skill.name());
        return decorate(button(skill == null ? Material.WHITE_STAINED_GLASS_PANE : skill.icon(), name, lore), slot == chosen);
    }

    private static ItemStack decorate(ItemStack item, boolean glint) {
        ItemMeta meta = item.getItemMeta();
        meta.addItemFlags(ItemFlag.values());
        if (glint) meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot < shown.size()) {
            report(player, onSkill(player, shown.get(slot), click));
        } else if (slot == PREVIOUS_SLOT) {
            page--;
        } else if (slot == NEXT_SLOT) {
            page++;
        } else if (slot >= FIRST_TAB_SLOT && slot < FIRST_TAB_SLOT + SkillCategory.values().length) {
            SkillCategory next = SkillCategory.values()[slot - FIRST_TAB_SLOT];
            if (next == SkillCategory.HIDDEN && listOf(player, next).isEmpty()) return;
            tab = next;
            page = 0;
        } else if (slot >= FIRST_EQUIP_SLOT && slot < FIRST_EQUIP_SLOT + SkillService.SLOTS) {
            int index = slot - FIRST_EQUIP_SLOT;
            if (click.isRightClick()) report(player, service.equip(player, index, null));
            else chosen = chosen == index ? -1 : index;
        } else if (slot == RESET_SLOT) {
            confirmReset(player);
            return;
        } else {
            return;
        }
        refresh(player);
    }

    /** 안내 문구를 돌려준다. 성공하면 null. */
    private String onSkill(Player player, SkillDefinition skill, ClickType click) {
        if (click == ClickType.DROP) return service.downgrade(player, skill);
        if (click.isRightClick()) return service.upgrade(player, skill);
        if (!click.isLeftClick()) return null;
        int target = chosen >= 0 ? chosen : service.emptySlot(player);
        if (target < 0) return "빈칸이 없습니다. 아래에서 바꿀 칸을 먼저 고르세요.";
        String problem = service.equip(player, target, skill);
        if (problem == null) chosen = -1;
        return problem;
    }

    private void confirmReset(Player player) {
        String problem = service.respecProblem(player);
        if (problem != null) {
            report(player, problem);
            return;
        }
        new ConfirmMenu(plugin(), "§8스킬 포인트 되돌리기", "§c모두 되돌릴까요?", List.of("§7배운 스킬과 장착은 그대로입니다."), () -> {
            // 창을 열어 둔 사이에 전투가 시작되거나 마을을 벗어났을 수 있다
            String late = service.respecProblem(player);
            if (late == null) service.resetPoints(player);
            else report(player, late);
            new SkillMenu(plugin(), service).open(player);
        }, () -> new SkillMenu(plugin(), service).open(player)).open(player);
    }

    private static void report(Player player, String problem) {
        if (problem == null) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.4f);
            return;
        }
        player.sendMessage("§c[스킬] " + problem);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
    }
}
