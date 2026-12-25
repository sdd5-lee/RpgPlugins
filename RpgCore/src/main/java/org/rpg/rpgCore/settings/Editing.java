package org.rpg.rpgCore.settings;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.ArrayList;
import java.util.List;

/**
 * 설정 창들이 함께 쓰는 것.
 *
 * @param plugin      창을 여는 플러그인. 꺼지면 창도 닫힌다
 * @param permissions 값을 바꿀 때마다 모두 다시 확인하는 권한
 */
public record Editing(Plugin plugin, RpgCoreApi core, List<String> permissions) {

    public Editing {
        permissions = List.copyOf(permissions);
    }

    public Editing(Plugin plugin, RpgCoreApi core, String permission) {
        this(plugin, core, List.of(permission));
    }

    public boolean allows(Player player) {
        return permissions.stream().allMatch(player::hasPermission);
    }

    /** 권한이 없으면 무엇이 필요한지 알리고 false를 돌려준다. */
    boolean checks(Player player) {
        if (allows(player)) return true;
        player.sendMessage("§c[설정] 고칠 권한이 없습니다: " + String.join(", ", permissions.stream().filter(permission -> !player.hasPermission(permission)).toList()));
        return false;
    }

    /**
     * 권한을 다시 확인하고 바꾼다. 규칙에 맞지 않으면({@link IllegalArgumentException}) 유저에게 이유를 알린다.
     *
     * @return 바꿨으면 true
     */
    public boolean run(Player player, Runnable change) {
        if (!checks(player)) return false;
        try {
            change.run();
            return true;
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c[설정] " + e.getMessage());
            return false;
        }
    }

    /** 권한이 하나 더 필요한 창. null이면 그대로다. */
    Editing with(String permission) {
        if (permission == null) return this;
        List<String> all = new ArrayList<>(permissions);
        all.add(permission);
        return new Editing(plugin, core, all);
    }
}
