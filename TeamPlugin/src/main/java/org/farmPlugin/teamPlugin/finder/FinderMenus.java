package org.farmPlugin.teamPlugin.finder;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.farmPlugin.teamPlugin.PartyActions;
import org.farmPlugin.teamPlugin.PartyMessages;
import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.party.Listing;
import org.farmPlugin.teamPlugin.party.PartyException;
import org.farmPlugin.teamPlugin.party.PartyService;
import org.rpg.rpgCore.menu.Menu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 파티 찾기 목록과 모집 올리기 창. */
public final class FinderMenus {

    private static final int LIST_ROWS = 6;
    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    private static final int RECRUIT_SLOT = 49;
    private static final int NEXT_SLOT = 53;
    private static final int PICK_ROWS = 3;
    private static final int PICK_SIZE = PICK_ROWS * 9;

    @FunctionalInterface
    private interface Action {
        void run() throws PartyException;
    }

    private final Plugin plugin;
    private final PartyService service;
    private final PartyActions actions;

    public FinderMenus(Plugin plugin, PartyService service, PartyActions actions) {
        this.plugin = plugin;
        this.service = service;
        this.actions = actions;
    }

    public void openList(Player player) {
        openList(player, 0);
    }

    private void openList(Player player, int page) {
        new ListMenu(page).open(player);
    }

    private static void attempt(Player player, Action action) {
        try {
            action.run();
        } catch (PartyException e) {
            PartyMessages.error(player, e.getMessage());
        }
    }

    private static ItemStack icon(Material material, int amount, String name, List<String> lore) {
        ItemStack item = Menu.button(material, name, lore);
        ItemMeta meta = item.getItemMeta();
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        item.setAmount(amount);
        return item;
    }

    /** 칸마다 누르면 할 일이 정해진 창. */
    private abstract class ButtonMenu extends Menu {

        private final Map<Integer, Consumer<Player>> buttons = new HashMap<>();

        private ButtonMenu(int rows, String title) {
            super(plugin, rows, title);
        }

        protected abstract void drawButtons(Player player);

        protected final void button(int slot, ItemStack icon, Consumer<Player> onClick) {
            set(slot, icon);
            buttons.put(slot, onClick);
        }

        @Override
        protected final void draw(Player player) {
            buttons.clear();
            drawButtons(player);
        }

        @Override
        protected final void onClick(Player player, int slot, ClickType click) {
            Consumer<Player> button = buttons.get(slot);
            if (button != null) button.accept(player);
        }
    }

    private final class ListMenu extends ButtonMenu {

        private final int page;

        private ListMenu(int page) {
            super(LIST_ROWS, "§8파티 찾기");
            this.page = page;
        }

        @Override
        protected void drawButtons(Player player) {
            List<Listing> listings = service.listings();
            // 보는 사이에 모집이 줄었을 수 있다
            int current = Math.min(page, Math.max(0, (listings.size() - 1) / PAGE_SIZE));
            int from = current * PAGE_SIZE;
            for (int i = 0; i < PAGE_SIZE && from + i < listings.size(); i++) {
                Listing listing = listings.get(from + i);
                button(i, listingIcon(listing), viewer -> {
                    viewer.closeInventory();
                    attempt(viewer, () -> actions.apply(viewer, listing.leaderName()));
                });
            }
            if (current > 0) {
                button(PREVIOUS_SLOT, icon(Material.ARROW, 1, "§f이전 쪽", List.of()), viewer -> openList(viewer, current - 1));
            }
            if (from + PAGE_SIZE < listings.size()) {
                button(NEXT_SLOT, icon(Material.ARROW, 1, "§f다음 쪽", List.of()), viewer -> openList(viewer, current + 1));
            }
            if (service.isRecruiting(player.getUniqueId())) {
                button(RECRUIT_SLOT, icon(Material.BARRIER, 1, "§c모집 내리기", List.of("§7파티장만 할 수 있습니다.")), viewer -> {
                    attempt(viewer, () -> actions.cancelRecruit(viewer));
                    openList(viewer, current);
                });
            } else {
                button(RECRUIT_SLOT, icon(Material.WRITABLE_BOOK, 1, "§a모집 올리기", List.of("§7목적과 인원을 고릅니다.")),
                        viewer -> new TargetMenu().open(viewer));
            }
        }

        private static ItemStack listingIcon(Listing listing) {
            List<String> lore = new ArrayList<>();
            lore.add("§7파티장: §f" + listing.leaderName());
            lore.add("§7인원: §f" + listing.memberNames().size() + " / " + listing.wanted());
            if (!listing.note().isEmpty()) lore.add("§7한마디: §f" + listing.note());
            lore.add("");
            for (String name : listing.memberNames()) lore.add("§8- §7" + name);
            lore.add("");
            lore.add("§e클릭하여 신청");
            return icon(listing.target().icon(), 1, "§6" + listing.target().name(), lore);
        }
    }

    private final class TargetMenu extends ButtonMenu {

        private TargetMenu() {
            super(PICK_ROWS, "§8모집 목적 고르기");
        }

        @Override
        protected void drawButtons(Player player) {
            int slot = 0;
            for (FinderTarget target : service.targets()) {
                if (slot >= PICK_SIZE) break;
                button(slot++, icon(target.icon(), 1, "§6" + target.name(),
                        List.of("§7" + target.minSize() + "명 이상", "", "§e클릭하여 고르기")), viewer -> new SizeMenu(target).open(viewer));
            }
        }
    }

    private final class SizeMenu extends ButtonMenu {

        private final FinderTarget target;

        private SizeMenu(FinderTarget target) {
            super(PICK_ROWS, "§8원하는 인원 고르기");
            this.target = target;
        }

        @Override
        protected void drawButtons(Player player) {
            int slot = 0;
            for (int size = target.minSize(); size <= service.settings().maxSize(); size++) {
                int wanted = size;
                button(slot++, icon(Material.PLAYER_HEAD, size, "§f" + size + "명", List.of("§7나를 포함한 인원", "", "§e클릭하여 올리기")), viewer -> {
                    viewer.closeInventory();
                    attempt(viewer, () -> actions.recruit(viewer, target.id(), wanted, ""));
                });
            }
        }
    }
}
