package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.api.MemberState;
import org.farmPlugin.teamPlugin.api.PartyApi;
import org.farmPlugin.teamPlugin.api.PartyView;
import org.farmPlugin.teamPlugin.party.PartyService;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

record PartyApiImpl(PartyService service) implements PartyApi {

    @Override
    public Optional<PartyView> getParty(UUID player) {
        return service.partyOf(player);
    }

    @Override
    public Optional<PartyView> getPartyById(UUID partyId) {
        return service.partyById(partyId);
    }

    @Override
    public boolean areTogether(UUID first, UUID second) {
        return service.areTogether(first, second);
    }

    @Override
    public List<Player> getOnlineMembers(Player player) {
        return service.partyOf(player.getUniqueId())
                .map(party -> party.members().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList())
                .orElseGet(() -> List.of(player));
    }

    @Override
    public void lock(UUID partyId, String reason) {
        service.lock(partyId, Objects.requireNonNull(reason, "reason"));
    }

    @Override
    public void unlock(UUID partyId) {
        service.unlock(partyId);
    }

    @Override
    public void setMemberState(UUID player, MemberState state) {
        service.setState(player, Objects.requireNonNull(state, "state"));
    }

    @Override
    public void addFinderTarget(FinderTarget target) {
        service.addTarget(Objects.requireNonNull(target, "target"));
    }
}
