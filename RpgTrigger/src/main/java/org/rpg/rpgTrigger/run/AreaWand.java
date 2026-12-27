package org.rpg.rpgTrigger.run;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgTrigger.content.Area;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 관리자가 구역의 두 모서리를 고르는 완드. */
public final class AreaWand {

    private static final Material LOOK = Material.BREEZE_ROD;
    /** 바닥을 골라도 그 위에 선 유저가 들어가게 한다. */
    private static final int HEADROOM = 3;

    private static final class Corners {
        private Location first;
        private Location second;
    }

    private final NamespacedKey key;
    private final Map<UUID, Corners> chosen = new HashMap<>();

    public AreaWand(Plugin plugin) {
        key = new NamespacedKey(plugin, "area_wand");
    }

    public ItemStack create() {
        ItemStack item = Menu.button(LOOK, "§b구역 완드", List.of("§7블록 좌클릭 §f첫 번째 모서리", "§7블록 우클릭 §f두 번째 모서리",
                "§8고른 뒤 /트리거 구역 <이름>", "§8바닥을 골라도 위로 " + HEADROOM + "칸을 더 넣습니다"));
        ItemMeta meta = item.getItemMeta();
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.BOOLEAN, true);
        item.setItemMeta(meta);
        return item;
    }

    boolean is(ItemStack item) {
        return item != null && item.getType() == LOOK && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(key);
    }

    void choose(Player player, Block block, boolean first) {
        Corners corners = chosen.computeIfAbsent(player.getUniqueId(), uuid -> new Corners());
        if (first) corners.first = block.getLocation();
        else corners.second = block.getLocation();
        player.sendMessage("§a[트리거] " + (first ? "첫" : "두") + " 번째 모서리: §f" + block.getX() + ", " + block.getY() + ", " + block.getZ());
        if (corners.first != null && corners.second != null) player.sendMessage("§7이제 §f/트리거 구역 <이름>§7으로 정합니다.");
    }

    /** @throws IllegalArgumentException 두 모서리를 고르지 않았으면 */
    public Area selection(Player player) {
        Corners corners = chosen.get(player.getUniqueId());
        if (corners == null || corners.first == null || corners.second == null) {
            throw new IllegalArgumentException("구역을 먼저 골라 주세요. /트리거 완드를 받아 두 모서리의 블록을 좌클릭하고 우클릭합니다.");
        }
        return Area.of(corners.first, corners.second, HEADROOM);
    }

    void forget(Player player) {
        chosen.remove(player.getUniqueId());
    }
}
