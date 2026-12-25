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

    boolean allows(Player player) {
        return permissions.stream().allMatch(player::hasPermission);
    }

    /** 권한이 하나 더 필요한 창. null이면 그대로다. */
    Editing with(String permission) {
        if (permission == null) return this;
        List<String> all = new ArrayList<>(permissions);
        all.add(permission);
        return new Editing(plugin, core, all);
    }
}
