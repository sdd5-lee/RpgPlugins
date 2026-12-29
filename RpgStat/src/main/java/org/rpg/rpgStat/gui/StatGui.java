package org.rpg.rpgStat.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.DropStat;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.api.StatSnapshot;
import org.rpg.rpgStat.core.StatService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 스탯 창. 포인트를 찍고, 조절권으로 되돌리고, 초기화를 확인한다. */
public final class StatGui implements Listener {

    private enum Mode {
        SPEND("§8내 스탯"),
        ADJUST("§8되돌릴 스탯 고르기"),
        RESET("§8스탯을 모두 되돌릴까요?");

        private final String title;

        Mode(String title) {
            this.title = title;
        }
    }

    private static final class Holder implements InventoryHolder {
        private final Mode mode;
        private Inventory inventory;

        private Holder(Mode mode) {
            this.mode = mode;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final int INFO_SLOT = 4;
    private static final int FIRST_STAT_SLOT = 11;
    private static final int DETAIL_SLOT = 22;
    private static final int CONFIRM_SLOT = 11;
    private static final int CANCEL_SLOT = 15;
    private static final int SHIFT_AMOUNT = 10;

    private final StatService service;
    private final StatItems items;

    public StatGui(StatService service, StatItems items) {
        this.service = service;
        this.items = items;
    }

    public void openStats(Player player) {
        open(player, Mode.SPEND);
    }

    private void open(Player player, Mode mode) {
        Holder holder = new Holder(mode);
        holder.inventory = Bukkit.createInventory(holder, 27, mode.title);
        render(player, holder);
        player.openInventory(holder.inventory);
    }

    private void render(Player player, Holder holder) {
        Inventory inventory = holder.inventory;
        inventory.setItem(INFO_SLOT, infoIcon(player));
        if (holder.mode == Mode.RESET) {
            inventory.setItem(CONFIRM_SLOT, icon(Material.LIME_WOOL, "§a모두 되돌리기", List.of("§7초기화권 1장을 씁니다.")));
            inventory.setItem(CANCEL_SLOT, icon(Material.RED_WOOL, "§c취소", List.of()));
            return;
        }
        for (GeneralStat stat : GeneralStat.values()) {
            inventory.setItem(FIRST_STAT_SLOT + stat.ordinal(), statIcon(player, stat, holder.mode));
        }
        inventory.setItem(DETAIL_SLOT, icon(Material.BOOK, "§e세부 스탯", detailLines(service.getStats(player))));
    }

    private ItemStack infoIcon(Player player) {
        List<String> lore = new ArrayList<>();
        lore.add("§7남은 포인트: §a" + service.getAvailablePoints(player));
        if (service.advisor() != null) {
            List<GeneralStat> recommended = service.advisor().recommended(player);
            lore.add("");
            if (recommended.isEmpty()) {
                lore.add("§7직업을 고르면 추천 스탯이 보입니다. §e/직업");
            } else {
                lore.add("§e★ 추천 §f" + String.join(" §7다음 §f", recommended.stream().map(GeneralStat::displayName).toList()));
                lore.add("§7자꾸 쓰러지면 " + GeneralStat.VITALITY.displayName() + "이나 " + GeneralStat.ENDURANCE.displayName() + "를 찍으세요.");
            }
        }
        return icon(Material.EXPERIENCE_BOTTLE, "§f레벨 §e" + service.getLevel(player), lore);
    }

    /** 1포인트를 찍으면 오르는 것과 지금 값. 직업 보너스는 따로 적는다. */
    private List<String> gainLines(Player player, GeneralStat stat) {
        StatSnapshot now = service.getStats(player);
        List<String> lines = new ArrayList<>();
        lines.add("§f1포인트마다");
        service.getPerPoint(stat).forEach((detail, amount) -> lines.add(gainLine(detail, amount, now, "")));
        if (service.advisor() != null) {
            service.advisor().bonus(player, stat).forEach((detail, amount) -> lines.add(gainLine(detail, amount, now, " §6직업 보너스")));
        }
        return lines;
    }

    private static String gainLine(DetailStat detail, double amount, StatSnapshot now, String note) {
        String unit = detail.percentUnit() ? "%" : "";
        return " §7" + detail.displayName() + " §a+" + BigDecimal.valueOf(amount).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + unit
                + " §8(지금 " + number(now.get(detail)) + unit + ")" + note;
    }

    private ItemStack statIcon(Player player, GeneralStat stat, Mode mode) {
        Material material = switch (stat) {
            case STRENGTH -> Material.IRON_SWORD;
            case DEXTERITY -> Material.FEATHER;
            case VITALITY -> Material.GOLDEN_APPLE;
            case WISDOM -> Material.ENCHANTED_BOOK;
            case ENDURANCE -> Material.SHIELD;
        };
        int points = service.getPoints(player, stat);
        double total = service.getStats(player).get(stat);
        List<String> lore = new ArrayList<>();
        lore.add("§7찍은 포인트: §f" + points + " / " + service.getStatCap());
        if (total != points) lore.add("§7버프와 장비 포함: §f" + number(total));
        lore.add("");
        lore.addAll(gainLines(player, stat));
        lore.add("");
        if (mode == Mode.SPEND) {
            lore.add("§e클릭 §7+1");
            lore.add("§e쉬프트 클릭 §7+" + SHIFT_AMOUNT);
        } else {
            lore.add("§e클릭 §7최대 " + service.settings().adjustAmount + "포인트 되돌리기");
            lore.add("§7조절권 1장을 씁니다.");
        }
        int rank = service.advisor() == null ? -1 : service.advisor().recommended(player).indexOf(stat);
        String mark = rank == 0 ? " §e★ 추천" : rank > 0 ? " §a☆ 그다음 추천" : "";
        ItemStack item = icon(material, "§6" + stat.displayName() + mark, lore);
        if (rank == 0) {
            ItemMeta meta = item.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static List<String> detailLines(StatSnapshot stats) {
        List<String> lines = new ArrayList<>();
        for (DetailStat stat : DetailStat.values()) {
            lines.add("§7" + stat.displayName() + ": §f" + number(stats.get(stat)) + (stat.percentUnit() ? "%" : ""));
        }
        lines.add("§7" + DropStat.LUCK.displayName() + ": §f" + number(stats.luck()));
        return lines;
    }

    /** 소수 첫째 자리까지. 정수면 소수점을 뺀다. */
    public static String number(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.format(Locale.ROOT, "%.1f", rounded);
    }

    private static ItemStack icon(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != holder.inventory) return;

        int slot = event.getSlot();
        if (holder.mode == Mode.RESET) {
            if (slot == CONFIRM_SLOT) confirmReset(player);
            if (slot == CONFIRM_SLOT || slot == CANCEL_SLOT) player.closeInventory();
            return;
        }
        int index = slot - FIRST_STAT_SLOT;
        if (index < 0 || index >= GeneralStat.values().length) return;
        GeneralStat stat = GeneralStat.values()[index];
        if (holder.mode == Mode.SPEND) spend(player, stat, event.isShiftClick() ? SHIFT_AMOUNT : 1);
        else adjust(player, stat);
        if (holder.mode == Mode.ADJUST && !items.has(player, StatItems.Type.ADJUST)) player.closeInventory();
        else render(player, holder);
    }

    /** 포인트를 찍지 못한 이유. */
    public static String refusal(StatService service, Player player, GeneralStat stat, int amount) {
        if (service.getPoints(player, stat) + (long) amount > service.getStatCap()) {
            return "§c[스탯] " + stat.displayName() + "은(는) " + service.getStatCap() + "까지만 찍을 수 있습니다. 지금: " + service.getPoints(player, stat);
        }
        return "§c[스탯] 포인트가 부족합니다. 남은 포인트: " + service.getAvailablePoints(player);
    }

    private void spend(Player player, GeneralStat stat, int wanted) {
        int amount = Math.min(wanted, Math.min(service.getAvailablePoints(player), service.getStatCap() - service.getPoints(player, stat)));
        if (!service.addPoints(player, stat, amount)) {
            player.sendMessage(refusal(service, player, stat, 1));
            return;
        }
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.4f);
    }

    private void adjust(Player player, GeneralStat stat) {
        if (service.getPoints(player, stat) <= 0) {
            player.sendMessage("§c[스탯] " + stat.displayName() + "에 찍은 포인트가 없습니다.");
            return;
        }
        if (!items.consume(player, StatItems.Type.ADJUST)) {
            player.sendMessage("§c[스탯] 스탯 조절권이 없습니다.");
            return;
        }
        int refunded = service.refundPoints(player, stat, service.settings().adjustAmount);
        player.sendMessage("§a[스탯] §f" + stat.displayName() + "에서 " + refunded + "포인트를 되돌렸습니다.");
    }

    private void confirmReset(Player player) {
        if (service.data(player).spentPoints() <= 0) {
            player.sendMessage("§c[스탯] 되돌릴 포인트가 없습니다.");
            return;
        }
        if (!items.consume(player, StatItems.Type.RESET)) {
            player.sendMessage("§c[스탯] 스탯 초기화권이 없습니다.");
            return;
        }
        player.sendMessage("§a[스탯] §f찍은 " + service.resetPoints(player) + "포인트를 모두 되돌렸습니다.");
    }

    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled 대신 아이템 사용이 막혔는지를 본다
    @EventHandler(priority = EventPriority.HIGH)
    public void onUseTicket(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.useItemInHand() == Event.Result.DENY) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        StatItems.Type type = items.typeOf(event.getItem());
        if (type == null) return;
        event.setCancelled(true);
        open(event.getPlayer(), type == StatItems.Type.RESET ? Mode.RESET : Mode.ADJUST);
    }
}
