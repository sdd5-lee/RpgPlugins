package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.party.PartyException;
import org.farmPlugin.teamPlugin.party.PartyService;

import java.util.UUID;

/** 규칙 확인 뒤 상대에게 알리는 일까지 묶은 행동. 명령어와 창이 함께 쓴다. */
public final class PartyActions {

    private final PartyService service;

    public PartyActions(PartyService service) {
        this.service = service;
    }

    public void invite(Player leader, Player target) throws PartyException {
        service.invite(leader.getUniqueId(), leader.getName(), target.getUniqueId(), target.getName());
        PartyMessages.info(leader, "§e" + target.getName() + "§f님을 초대했습니다.");
        PartyMessages.ask(target, leader.getName() + "님이 파티에 초대했습니다.", leader.getName());
    }

    public void apply(Player player, String leaderName) throws PartyException {
        UUID leaderId = service.apply(player.getUniqueId(), player.getName(), leaderName);
        PartyMessages.info(player, "§e" + service.nameOf(leaderId) + "§f님의 파티에 신청했습니다.");
        Player leader = Bukkit.getPlayer(leaderId);
        if (leader != null) PartyMessages.ask(leader, player.getName() + "님이 파티에 신청했습니다.", player.getName());
    }

    public void deny(Player player, String otherName) throws PartyException {
        UUID other = service.deny(player.getUniqueId(), otherName);
        PartyMessages.info(player, "거절했습니다.");
        PartyMessages.info(other, "§e" + player.getName() + "§f님이 거절했습니다.");
    }

    public void recruit(Player leader, String targetName, int wanted, String note) throws PartyException {
        service.recruit(leader.getUniqueId(), leader.getName(), targetName, wanted, note);
        PartyMessages.info(leader, "파티 찾기에 올렸습니다. 내리려면 /파티 모집 취소");
    }

    public void cancelRecruit(Player leader) throws PartyException {
        service.cancelRecruit(leader.getUniqueId());
        PartyMessages.info(leader, "모집을 내렸습니다.");
    }
}
