package org.Economy.utilityCore.commandblacks;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.List;

public class CommandBlockListener implements Listener {

    private final CommandBlockManager commandBlockManager;

    public CommandBlockListener(CommandBlockManager commandBlockManager) {
        this.commandBlockManager = commandBlockManager;
    }

    @EventHandler
    public void onBlockRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        if (event.getHand() != EquipmentSlot.HAND) return;

        Block block = event.getClickedBlock();
        if (block == null || block.getType() == Material.AIR) return;

        List<String> commands = commandBlockManager.getCommands(block);
        if (commands == null || commands.isEmpty()) return;

        event.setCancelled(true);

        Player player = event.getPlayer();
        for (String rawCommand : commands) {
            String command = rawCommand
                    .replace("{player}", player.getName())
                    .replace("{world}", player.getWorld().getName());

            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        }
    }
}