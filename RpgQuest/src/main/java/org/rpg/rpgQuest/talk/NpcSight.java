package org.rpg.rpgQuest.talk;

import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Npc;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 정한 유저에게만 보이는 인물. FancyNpcs에서 permission_required로 둔 NPC는 이 권한이 있는 유저에게만 보인다. */
public final class NpcSight {

    private final Plugin plugin;
    private final Content content;
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();

    public NpcSight(Plugin plugin, Content content) {
        this.plugin = plugin;
        this.content = content;
    }

    /** 1초마다 부른다. 바뀐 것만 고친다. */
    public void tick(Player player) {
        for (Npc npc : content.npcs().all()) {
            if (npc.visible() == null) continue;
            String permission = "fancynpcs.npc." + npc.id() + ".see";
            boolean visible = npc.visible().isMet(player);
            // OP는 권한을 모두 가지므로 보이지 않을 때도 거짓으로 적어 둔다
            PermissionAttachment attachment = attachments.computeIfAbsent(player.getUniqueId(), uuid -> player.addAttachment(plugin));
            Boolean before = attachment.getPermissions().get(permission.toLowerCase(java.util.Locale.ROOT));
            if (before == null || before != visible) attachment.setPermission(permission, visible);
        }
    }

    public void quit(Player player) {
        PermissionAttachment attachment = attachments.remove(player.getUniqueId());
        if (attachment != null) attachment.remove();
    }
}
