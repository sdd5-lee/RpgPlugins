package org.farmPlugin.teamPlugin;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.farmPlugin.teamPlugin.party.PartyService;
import org.farmPlugin.teamPlugin.sidebar.PartySidebar;

import java.util.UUID;

/** 접속이 끊긴 자리를 남겼다가 돌아오면 이어 준다. */
final class ConnectionListener implements Listener {

    private final PartyService service;
    private final PartySidebar sidebar;

    ConnectionListener(PartyService service, PartySidebar sidebar) {
        this.service = service;
        this.sidebar = sidebar;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (service.connected(player.getUniqueId(), player.getName())) tellOthers(player, "님이 돌아왔습니다.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        sidebar.forget(player);
        if (service.disconnected(player.getUniqueId())) {
            tellOthers(player, "님의 접속이 끊겼습니다. " + PartyMessages.duration(service.settings().seatMillis()) + " 동안 자리를 남겨 둡니다.");
        }
    }

    private void tellOthers(Player player, String text) {
        service.partyOf(player.getUniqueId()).ifPresent(party -> {
            for (UUID member : party.members()) {
                if (!member.equals(player.getUniqueId())) PartyMessages.info(member, "§e" + player.getName() + "§f" + text);
            }
        });
    }
}
