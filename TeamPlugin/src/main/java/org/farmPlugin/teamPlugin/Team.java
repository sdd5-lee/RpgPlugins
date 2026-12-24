package org.farmPlugin.teamPlugin;

import java.util.ArrayList;
import java.util.List;

public class Team {
    private String name;
    private String leader;
    private final List<String> members = new ArrayList<>();
    private final List<String> invitedPlayers = new ArrayList<>();

    public Team(String name, String leader) {
        this.name = name;
        this.leader = leader;
        this.members.add(leader);
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getLeader() { return leader; }
    public void setLeader(String leader) { this.leader = leader; }

    public List<String> getMembers() { return members; }

    public void addMember(String player) {
        if (!members.contains(player)) members.add(player);
    }

    public void removeMember(String player) {
        members.remove(player);
    }

    public void invite(String player) {
        if (!invitedPlayers.contains(player)) {
            if (invitedPlayers.size() >= 10) {
                invitedPlayers.remove(0);
            }
            invitedPlayers.add(player);
        }
    }
    public boolean isInvited(String player) {
        return invitedPlayers.contains(player);
    }
    public void removeInvite(String player) {
        invitedPlayers.remove(player);
    }
}