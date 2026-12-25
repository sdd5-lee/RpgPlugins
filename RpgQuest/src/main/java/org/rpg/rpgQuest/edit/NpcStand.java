package org.rpg.rpgQuest.edit;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.rpg.rpgQuest.content.Names;
import org.rpg.rpgQuest.content.Npc;

import java.util.List;

/**
 * FancyNpcs의 명령어로 NPC를 세운다. 명령어를 쓰는 유저에게 FancyNpcs의 권한이 있어야 한다.
 * 이미 있는 NPC면 만들기만 실패하고, 나머지로 옮기고 다시 연결한다.
 */
final class NpcStand {

    private NpcStand() {
    }

    static void place(Player player, Npc npc) {
        if (npc == null) throw new IllegalArgumentException("잠긴 인물입니다. 잘못된 곳을 먼저 고쳐 주세요.");
        String talk = "퀘스트관리 대화 {player} " + npc.id();
        if (!Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
            throw new IllegalArgumentException("FancyNpcs가 없습니다. 다른 NPC 플러그인을 쓴다면, 클릭했을 때 콘솔이 '" + talk + "'를 쓰게 해 주세요.");
        }
        // FancyNpcs는 이 글자만 이름으로 받는다
        if (!npc.id().matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("NPC로 세우려면 인물의 이름(npcs.yml)이 영문이어야 합니다: " + npc.id());
        player.closeInventory();
        for (String command : List.of("create " + npc.id(), "move_here " + npc.id(), "displayname " + npc.id() + " " + Names.plain(npc.name()),
                "action " + npc.id() + " ANY_CLICK clear", "action " + npc.id() + " ANY_CLICK add console_command " + talk,
                "visibility " + npc.id() + (npc.visible() == null ? " all" : " permission_required"))) {
            player.performCommand("npc " + command);
        }
        player.sendMessage("§a[퀘스트] §f" + npc.name() + "§a을(를) 세우고 대화를 연결했습니다. 클릭해서 확인해 주세요.");
    }
}
