package org.farmPlugin.teamPlugin.finder;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.farmPlugin.teamPlugin.PartyActions;
import org.farmPlugin.teamPlugin.PartyMessages;
import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.menu.Menu;
import org.farmPlugin.teamPlugin.party.Listing;
import org.farmPlugin.teamPlugin.party.PartyException;
import org.farmPlugin.teamPlugin.party.PartyService;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** 파티 찾기 목록과 모집 올리기 창. */
public final class FinderMenus {

    private static final int LIST_SIZE = 54;
    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    private static final int RECRUIT_SLOT = 49;
    private static final int NEXT_SLOT = 53;
    private static final int PICK_SIZE = 27;

    @FunctionalInterface
    private interface Action {
        void run() throws PartyException;
    }

    private final PartyService service;
    private final PartyActions actions;

    public FinderMenus(PartyService service, PartyActions actions) {
        this.service = service;
        this.actions = actions;
    }

    public void openList(Player player) {
        openList(player, 0);
    }

    private void openList(Player player, int page) {
        new ListMenu(page, service.isRecruiting(player.getUniqueId())).open(player);
    }

    private static void attempt(Player player, Action action) {
        try {
            action.run();
        } catch (PartyException e) {
            PartyMessages.error(player, e.getMessage());
        }
    }

    private final class ListMenu extends Menu {

        private ListMenu(int page, boolean recruiting) {
            super(LIST_SIZE, "§8파티 찾기");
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
            if (recruiting) {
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

    private final class TargetMenu extends Menu {

        private TargetMenu() {
            super(PICK_SIZE, "§8모집 목적 고르기");
            Collection<FinderTarget> targets = service.targets();
            int slot = 0;
            for (FinderTarget target : targets) {
                if (slot >= PICK_SIZE) break;
                button(slot++, icon(target.icon(), 1, "§6" + target.name(),
                        List.of("§7" + target.minSize() + "명 이상", "", "§e클릭하여 고르기")), viewer -> new SizeMenu(target).open(viewer));
            }
        }
    }

    private final class SizeMenu extends Menu {

        private SizeMenu(FinderTarget target) {
            super(PICK_SIZE, "§8원하는 인원 고르기");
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
