package org.farmPlugin.teamPlugin.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.PartyMessages;
import org.farmPlugin.teamPlugin.api.PartyView;
import org.farmPlugin.teamPlugin.party.PartyService;

import java.util.List;
import java.util.UUID;

/** /파티채팅. 파티원에게만 말한다. */
public final class PartyChatCommand implements TabExecutor {

    private final PartyService service;

    public PartyChatCommand(PartyService service) {
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (args.length == 0) {
            PartyMessages.error(player, "사용법: /파티채팅 <할 말>");
            return true;
        }
        PartyView party = service.partyOf(player.getUniqueId()).orElse(null);
        if (party == null) {
            PartyMessages.error(player, "파티가 없습니다.");
            return true;
        }
        String text = "§b[파티] §e" + player.getName() + "§f: " + String.join(" ", args);
        for (UUID member : party.members()) {
            Player target = Bukkit.getPlayer(member);
            if (target != null) target.sendMessage(text);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
