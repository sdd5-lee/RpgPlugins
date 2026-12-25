package org.rpg.rpgMob.link;

import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.api.PartyApi;

import java.util.List;

/** TeamPlugin의 클래스를 쓰므로 그 플러그인이 있을 때만 만든다. */
public record TeamParty(PartyApi api) implements Party {

    @Override
    public List<Player> online(Player player) {
        return api.getOnlineMembers(player);
    }
}
