package org.rpg.rpgCore.menu;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.core.CoreService;
import org.rpg.rpgCore.core.Mail;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** 인벤토리에 들어가지 못한 아이템을 받는 창. */
public final class MailboxMenu extends Menu {

    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    private static final int TAKE_ALL_SLOT = 49;
    private static final int NEXT_SLOT = 53;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final CoreService service;
    private int page;
    /** 지금 보이는 칸. 그사이 목록이 바뀌어도 누른 아이템을 그대로 가리킨다. */
    private List<Mail> shown = List.of();

    public MailboxMenu(Plugin plugin, CoreService service) {
        super(plugin, 6, "§8보관함");
        this.service = service;
    }

    @Override
    protected void draw(Player player) {
        List<Mail> all = service.mailbox(player);
        int lastPage = Math.max(0, (all.size() - 1) / PAGE_SIZE);
        page = Math.clamp(page, 0, lastPage);
        shown = List.copyOf(all.subList(page * PAGE_SIZE, Math.min(all.size(), (page + 1) * PAGE_SIZE)));
        for (int i = 0; i < shown.size(); i++) set(i, icon(shown.get(i)));

        if (page > 0) set(PREVIOUS_SLOT, button(Material.ARROW, "§f이전 쪽", List.of()));
        if (page < lastPage) set(NEXT_SLOT, button(Material.ARROW, "§f다음 쪽", List.of()));
        set(TAKE_ALL_SLOT, button(Material.CHEST, "§a모두 받기", List.of("§7남은 아이템: §f" + all.size() + "칸", "§7자리가 모자라면 남은 것은 그대로 있습니다.")));
    }

    private ItemStack icon(Mail mail) {
        List<String> info = new ArrayList<>(List.of("§7받은 곳: §f" + mail.origin(), "§7날짜: §f" + DATE.format(Instant.ofEpochMilli(mail.time()))));
        ItemStack item = mail.item(plugin().getLogger());
        if (item == null) {
            info.add("§c관리자에게 알려 주세요. 원본은 남아 있습니다.");
            return button(Material.BARRIER, "§c읽을 수 없는 아이템", info);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add("");
        lore.addAll(info);
        lore.add("§e클릭하여 받기");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot < shown.size()) {
            take(player, List.of(shown.get(slot)));
        } else if (slot == TAKE_ALL_SLOT) {
            take(player, List.copyOf(service.mailbox(player)));
        } else if (slot == PREVIOUS_SLOT || slot == NEXT_SLOT) {
            page += slot == NEXT_SLOT ? 1 : -1;
            refresh(player);
        }
    }

    private void take(Player player, List<Mail> mails) {
        service.takeMail(player, mails, () -> {
            if (isOpenFor(player)) refresh(player);
        });
        // 저장하는 동안 이미 뺀 아이템이 보이지 않게 한다
        refresh(player);
    }
}
