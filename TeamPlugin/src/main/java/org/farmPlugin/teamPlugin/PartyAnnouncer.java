package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.farmPlugin.teamPlugin.api.PartyChangeEvent;
import org.farmPlugin.teamPlugin.api.PartyView;
import org.farmPlugin.teamPlugin.party.PartyListener;

import java.util.UUID;
import java.util.function.IntSupplier;

/** 파티가 바뀌면 파티원에게 알리고, 다른 플러그인에게 이벤트로 알린다. */
final class PartyAnnouncer implements PartyListener {

    private final IntSupplier maxSize;

    PartyAnnouncer(IntSupplier maxSize) {
        this.maxSize = maxSize;
    }

    @Override
    public void changed(PartyView party, PartyChangeEvent.Reason reason, UUID player, String name) {
        switch (reason) {
            case CREATED -> PartyMessages.info(player, "파티를 만들었습니다.");
            case JOINED -> PartyMessages.broadcast(party, "§e" + name + "§f님이 들어왔습니다. (" + party.size() + "/" + maxSize.getAsInt() + ")");
            case LEFT -> {
                PartyMessages.info(player, "파티에서 나왔습니다.");
                PartyMessages.broadcast(party, "§e" + name + "§f님이 나갔습니다.");
            }
            case KICKED -> {
                PartyMessages.info(player, "파티에서 추방되었습니다.");
                PartyMessages.broadcast(party, "§e" + name + "§f님이 추방되었습니다.");
            }
            case EXPIRED -> PartyMessages.broadcast(party, "§e" + name + "§f님이 돌아오지 않아 파티에서 빠졌습니다.");
            case LEADER_CHANGED -> PartyMessages.broadcast(party, "이제 §e" + name + "§f님이 파티장입니다.");
            case DISBANDED -> PartyMessages.broadcast(party, "파티가 해체되었습니다.");
        }
        Bukkit.getPluginManager().callEvent(new PartyChangeEvent(party, reason, player));
    }

    @Override
    public void listingFilled(PartyView party) {
        PartyMessages.broadcast(party, "원하는 인원이 모여 모집을 내렸습니다.");
    }
}
