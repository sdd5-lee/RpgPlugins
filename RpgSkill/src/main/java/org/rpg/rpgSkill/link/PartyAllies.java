package org.rpg.rpgSkill.link;

import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.api.PartyApi;

import java.util.function.BiPredicate;

/** 같은 파티면 동료로 본다. TeamPlugin의 클래스를 쓰므로 그 플러그인이 있을 때만 만든다. */
public final class PartyAllies implements BiPredicate<Player, Player> {

    private final PartyApi parties;

    public PartyAllies(PartyApi parties) {
        this.parties = parties;
    }

    @Override
    public boolean test(Player player, Player other) {
        return parties.areTogether(player.getUniqueId(), other.getUniqueId());
    }
}
