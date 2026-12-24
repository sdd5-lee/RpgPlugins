package org.farmPlugin.teamPlugin;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.TeamManager;

public class TeamExpansion extends PlaceholderExpansion {
    @Override
    public String getIdentifier() { return "team"; } // PAPI 변수명: %team_xxx%
    @Override
    public String getAuthor() { return "YourName"; }
    @Override
    public String getVersion() { return "1.0.0"; }
    @Override
    public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null || !player.isOnline()) return "";
        Player p = player.getPlayer();

        if (params.equalsIgnoreCase("name")) {
            var teamData = TeamManager.getPlayerTeam(p);
            return teamData != null ? teamData.getName() : "소속 없음";
        }
        return null;
    }
}