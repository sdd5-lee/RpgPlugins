package org.farmPlugin.jobs.tab;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.farmPlugin.jobs.JobAndBagPlugin;

public class JobExpansion extends PlaceholderExpansion {

    private final JobAndBagPlugin plugin;

    public JobExpansion(JobAndBagPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() { return "job"; } // PAPI 변수명: %job_xxx%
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

        var jobData = plugin.getDataManager().getJobData(p.getUniqueId());

        if (jobData != null && jobData.getCurrentJob() != null) {
            if (params.equalsIgnoreCase("name")) return jobData.getCurrentJob().getName();
            if (params.equalsIgnoreCase("tier")) return jobData.getCurrentTier().getName();
        }

        if (params.equalsIgnoreCase("name")) return "무직";
        return "-";
    }
}