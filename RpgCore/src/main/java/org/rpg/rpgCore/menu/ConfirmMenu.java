package org.rpg.rpgCore.menu;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.plugin.Plugin;

import java.util.List;

/** 예나 아니오를 묻는 창. 고르면 창을 닫고 한 번만 알린다. 그냥 닫으면 아무 일도 하지 않는다. */
public final class ConfirmMenu extends Menu {

    private static final int YES_SLOT = 11;
    private static final int INFO_SLOT = 13;
    private static final int NO_SLOT = 15;

    private final String question;
    private final List<String> details;
    private final Runnable onYes;
    private final Runnable onNo;

    /** @param onNo 아니오를 눌렀을 때 할 일. 없으면 null */
    public ConfirmMenu(Plugin plugin, String title, String question, List<String> details, Runnable onYes, Runnable onNo) {
        super(plugin, 3, title);
        this.question = question;
        this.details = List.copyOf(details);
        this.onYes = onYes;
        this.onNo = onNo;
    }

    @Override
    protected void draw(Player player) {
        set(YES_SLOT, button(Material.LIME_CONCRETE, "§a예", List.of()));
        set(INFO_SLOT, button(Material.PAPER, question, details));
        set(NO_SLOT, button(Material.RED_CONCRETE, "§c아니오", List.of()));
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot != YES_SLOT && slot != NO_SLOT) return;
        player.closeInventory();
        if (slot == YES_SLOT) onYes.run();
        else if (onNo != null) onNo.run();
    }
}
