package org.rpg.rpgDungeon.edit;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgDungeon.RpgDungeon;
import org.rpg.rpgDungeon.content.Content;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** 게임 안에서 던전, 보스, 방을 만들고 고치는 창을 연다. */
public final class Editor {

    public static final String PERMISSION = "rpgdungeon.admin";

    private record Tile(ItemStack icon, BiConsumer<Player, Runnable> open) {
    }

    private final RpgDungeon plugin;
    private final Content content;
    private final Editing editing;
    private final Kinds kinds;

    public Editor(RpgDungeon plugin) {
        this.plugin = plugin;
        this.content = plugin.content();
        this.editing = new Editing(plugin, plugin.core(), PERMISSION);
        this.kinds = new Kinds(this);
    }

    RpgDungeon plugin() {
        return plugin;
    }

    Content content() {
        return content;
    }

    /** 권한을 확인하고, 규칙에 맞지 않는 값이면 이유를 알린다. 바꿨으면 true. */
    static boolean guard(Player player, Runnable change) {
        if (!player.hasPermission(PERMISSION)) {
            player.sendMessage("§c[던전] 고칠 권한이 없습니다.");
            return false;
        }
        try {
            change.run();
            return true;
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c[던전] " + e.getMessage());
            return false;
        }
    }

    /** @param back 뒤로 갈 곳. 없으면 null */
    public void openHub(Player player, Runnable back) {
        List<Tile> tiles = new ArrayList<>();
        for (Kind kind : kinds.all()) {
            tiles.add(new Tile(Menu.button(kind.icon(), "§b" + kind.noun(), List.of("§7" + kind.help(), "§f" + kind.store().ids().size() + "개",
                    kind.store().problems().isEmpty() ? "§e클릭하면 엽니다." : "§c잠긴 것 " + kind.store().problems().size() + "개")),
                    (viewer, here) -> new KindMenu(this, kind, here).open(viewer)));
        }
        tiles.add(new Tile(Menu.button(Material.COMPARATOR, "§b기본 설정", List.of("§7열 수 있는 수, 쓰러짐, 인원 배율, 하루 보상", "§e클릭하면 엽니다.")),
                (viewer, here) -> new SettingsMenu(editing, "§8기본 설정", content.config(), kinds.settings(), here).open(viewer)));
        tiles.add(new Tile(Menu.button(Material.SPYGLASS, "§b빠진 것 확인", List.of("§7정하지 않은 구역과 자리, 없는 몬스터를", "§7채팅으로 보여 줍니다.")),
                (viewer, here) -> viewer.performCommand("던전관리 확인")));
        new PagedMenu<Tile>(plugin, "§8던전 관리", back) {
            @Override
            protected List<Tile> entries(Player viewer) {
                return tiles;
            }

            @Override
            protected ItemStack icon(Player viewer, Tile tile) {
                return tile.icon();
            }

            @Override
            protected void onPick(Player viewer, Tile tile, ClickType click) {
                guard(viewer, () -> tile.open().accept(viewer, () -> openHub(viewer, back)));
            }
        }.open(player);
    }

    void open(Player player, Kind kind, String id, Runnable back) {
        new SettingsMenu(editing, "§8" + kind.noun() + ": " + label(kind, id), new StoreNode(content, kind.store(), id), now -> kind.fields().apply(id, now), back).open(player);
    }

    /** 이름만 물어보고 만든 뒤 고치는 창을 연다. */
    void create(Player player, Kind kind, Runnable back) {
        ChatPrompt.ask(plugin, player, "새 " + kind.noun() + "의 이름을 입력하세요.", name -> {
            String[] id = new String[1];
            boolean made = guard(player, () -> {
                id[0] = Content.newId(kind.store(), name, kind.fallbackId());
                content.add(kind.store(), id[0], section -> kind.fill().accept(section, name));
            });
            if (made) open(player, kind, id[0], back);
            else back.run();
        }, back);
    }

    String label(Kind kind, String id) {
        ConfigurationSection section = kind.store().exists(id) ? kind.store().raw(id) : null;
        return section == null ? id : ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', section.getString("name", id)));
    }
}
