package org.rpg.rpgItem.gui;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.GradeRule;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.item.ItemText;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** 등록된 모든 장비를 보고, 클릭해서 새로 하나 꺼내는 관리자 창. 넣어 두는 창고가 아니라서 꺼내도 줄지 않는다. */
final class EquipmentStorageMenu extends PagedMenu<ItemDef.Equipment> {

    private static final String PREFIX = "§a[장비보관함] ";
    private static final String ERROR = "§c[장비보관함] ";
    private static final int EMPTY_SLOT = 22;
    private static final int KIND_SLOT = 46;
    private static final int GRADE_SLOT = 47;
    private static final int SEARCH_SLOT = 48;
    private static final int HELP_SLOT = 51;

    private final Menus menus;
    /** 무기 종류나 부위의 이름. null이면 전체. */
    private String kind;
    /** null이면 전체. */
    private Grade grade;
    /** 비어 있으면 모두 보인다. */
    private String keyword;

    EquipmentStorageMenu(Menus menus, String keyword) {
        super(menus.plugin(), "§8장비 보관함", null);
        this.menus = menus;
        this.keyword = keyword;
    }

    @Override
    protected List<ItemDef.Equipment> entries(Player player) {
        return all().stream()
                .filter(def -> kind == null || kind.equals(ItemText.kind(def)))
                .filter(def -> grade == null || grade == def.grade())
                .filter(this::matches)
                .toList();
    }

    /** 무기, 보조 장비, 방어구 차례로 놓고, 같은 종류 안에서는 낮은 등급과 낮은 레벨부터 놓는다. */
    private List<ItemDef.Equipment> all() {
        Content content = menus.content().get();
        List<String> types = List.copyOf(content.weaponTypes().keySet());
        return content.items().values().stream()
                .filter(ItemDef.Equipment.class::isInstance).map(ItemDef.Equipment.class::cast)
                .sorted(Comparator.comparing(ItemDef.Equipment::slot)
                        .thenComparing(def -> def.weaponType() == null ? -1 : types.indexOf(def.weaponType().id()))
                        .thenComparing(ItemDef.Equipment::grade)
                        .thenComparing(ItemDef.Equipment::level))
                .toList();
    }

    /** 띄어쓰기와 대소문자는 달라도 찾는다. */
    private boolean matches(ItemDef.Equipment def) {
        String wanted = searchable(keyword);
        return searchable(def.id()).contains(wanted) || searchable(def.name()).contains(wanted);
    }

    private static String searchable(String text) {
        return ChatColor.stripColor(text).replace(" ", "").toLowerCase(Locale.ROOT);
    }

    @Override
    protected ItemStack icon(Player player, ItemDef.Equipment def) {
        List<String> lines = new ArrayList<>(List.of("§8" + def.id()));
        int options = menus.content().get().rule(def.grade()).options();
        if (options > 0) lines.add("§7꺼낼 때 추가 옵션 " + options + "개를 무작위로 뽑습니다.");
        lines.add("§e클릭하면 하나 꺼냅니다.");
        return Icons.with(menus.items().sample(def), lines);
    }

    @Override
    protected void onPick(Player player, ItemDef.Equipment def, ClickType click) {
        // 창을 열어 둔 사이에 권한이 없어졌을 수 있다
        if (!menus.editing().allows(player)) {
            player.sendMessage(ERROR + "꺼낼 권한이 없습니다.");
            return;
        }
        // 가득 찼을 때도 주면 유저 보관함에 계속 쌓인다
        if (player.getInventory().firstEmpty() < 0) {
            player.sendMessage(ERROR + "인벤토리에 빈칸이 없습니다.");
            return;
        }
        List<ItemStack> items = menus.items().create(def.id(), 1);
        if (items.isEmpty()) {
            player.sendMessage(ERROR + "없어진 장비입니다: " + def.id());
            refresh(player);
            return;
        }
        menus.core().giveItems(player, items, "장비 보관함");
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1, 1);
        player.sendMessage(PREFIX + ItemText.name(menus.content().get(), def) + "§a 하나를 꺼냈습니다.");
    }

    @Override
    protected void drawExtra(Player player) {
        int found = entries(player).size();
        if (found == 0) set(EMPTY_SLOT, button(Material.BARRIER, "§c조건에 맞는 장비가 없습니다.", List.of("§7아래에서 종류, 등급, 검색어를 바꿔 보세요.")));

        set(KIND_SLOT, button(Material.IRON_SWORD, "§f종류: §e" + (kind == null ? "전체" : kind), choices(kinds(), kind)));
        List<String> grades = new ArrayList<>();
        for (Grade value : Grade.values()) grades.add(gradeName(value));
        set(GRADE_SLOT, button(Material.AMETHYST_SHARD, "§f등급: " + (grade == null ? "§e전체" : gradeName(grade)),
                choices(grades, grade == null ? null : gradeName(grade))));
        set(SEARCH_SLOT, button(Material.NAME_TAG, "§f검색: " + (keyword.isEmpty() ? "§7없음" : "§e" + keyword),
                List.of("§7왼쪽: 이름을 채팅으로 입력", "§7오른쪽: 검색어 지우기")));
        set(HELP_SLOT, button(Material.BOOK, "§f장비 " + found + "개",
                List.of("§7꺼내도 줄지 않고 새로 만들어집니다.", "§7장비 고치기: /장비관리 수정")));
    }

    /** 고를 수 있는 것을 모두 보여 주고 지금 고른 것을 표시한다. */
    private static List<String> choices(List<String> values, String now) {
        List<String> lines = new ArrayList<>(List.of((now == null ? "§e▶ " : "§7   ") + "전체"));
        for (String value : values) lines.add((value.equals(now) ? "§e▶ " : "§7   ") + value);
        lines.add("");
        lines.add("§7왼쪽 다음 · 오른쪽 이전 · 쉬프트 전체");
        return lines;
    }

    /** 장비가 하나라도 있는 종류만. */
    private List<String> kinds() {
        return all().stream().map(ItemText::kind).distinct().toList();
    }

    private String gradeName(Grade value) {
        GradeRule rule = menus.content().get().rule(value);
        return rule.color() + rule.name();
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        switch (slot) {
            case KIND_SLOT -> kind = next(kinds(), kind, click);
            case GRADE_SLOT -> grade = next(List.of(Grade.values()), grade, click);
            case SEARCH_SLOT -> {
                if (!click.isRightClick()) {
                    ChatPrompt.ask(plugin(), player, "찾을 장비의 이름을 입력하세요.", text -> {
                        keyword = text;
                        toFirstPage();
                        show(player);
                    }, () -> show(player));
                    return;
                }
                keyword = "";
            }
            default -> {
                return;
            }
        }
        toFirstPage();
        refresh(player);
    }

    /** 전체(null)와 values를 차례로 돈다. */
    private static <T> T next(List<T> values, T now, ClickType click) {
        if (click.isShiftClick()) return null;
        int index = now == null ? 0 : values.indexOf(now) + 1;
        int moved = Math.floorMod(index + (click.isRightClick() ? -1 : 1), values.size() + 1);
        return moved == 0 ? null : values.get(moved - 1);
    }
}
