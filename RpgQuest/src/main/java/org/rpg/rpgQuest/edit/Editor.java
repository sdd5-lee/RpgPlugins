package org.rpg.rpgQuest.edit;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Names;
import org.rpg.rpgQuest.content.Npc;
import org.rpg.rpgQuest.content.Place;
import org.rpg.rpgQuest.content.Quest;
import org.rpg.rpgQuest.content.RpgWorld;
import org.rpg.rpgQuest.content.Spot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** 게임 안에서 퀘스트와 이야기를 만들고 고치는 창을 연다. */
public final class Editor {

    public static final String PERMISSION = "rpgquest.admin";
    static final List<String> NEXT_HELP = List.of("§7이름만 입력하면 이 퀘스트를 끝낸 뒤", "§7이어지는 퀘스트를 만듭니다.",
            "§7주는 인물, 종류, 레벨은 이 퀘스트에서 이어받습니다.");

    private record Tile(ItemStack icon, BiConsumer<Player, Runnable> open) {
    }

    private final RpgQuest plugin;
    private final Content content;
    private final Editing editing;
    private final Kinds kinds;

    public Editor(RpgQuest plugin) {
        this.plugin = plugin;
        this.content = plugin.content();
        this.editing = new Editing(plugin, plugin.core(), PERMISSION);
        this.kinds = new Kinds(this);
    }

    RpgQuest plugin() {
        return plugin;
    }

    Content content() {
        return content;
    }

    /** 권한을 확인하고, 규칙에 맞지 않는 값이면 이유를 알린다. 바꿨으면 true. */
    static boolean guard(Player player, Runnable change) {
        if (!player.hasPermission(PERMISSION)) {
            player.sendMessage("§c[퀘스트] 고칠 권한이 없습니다.");
            return false;
        }
        try {
            change.run();
            return true;
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c[퀘스트] " + e.getMessage());
            return false;
        }
    }

    // ==========================================
    // 창 열기
    // ==========================================

    /** @param back 뒤로 갈 곳. 없으면 null */
    public void openHub(Player player, Runnable back) {
        List<Tile> tiles = new ArrayList<>();
        for (Kind kind : kinds.all()) {
            tiles.add(new Tile(Menu.button(kind.icon(), "§b" + kind.noun(), List.of("§7" + kind.help(), "§f" + kind.store().ids().size() + "개",
                    kind.store().problems().isEmpty() ? "§e클릭하면 엽니다." : "§c잠긴 것 " + kind.store().problems().size() + "개")), (viewer, here) -> openList(viewer, kind, here)));
        }
        tiles.add(new Tile(Menu.button(Material.ARMOR_STAND, "§bNPC 세우기", List.of("§7목록에서 고르면 지금 서 있는 곳에 섭니다.", "§e클릭하면 엽니다.")), this::openNpcStand));
        tiles.add(new Tile(Menu.button(Material.COMPARATOR, "§b기본 설정", List.of("§7대화 속도, 불씨와 도감 보상, 두 결말", "§e클릭하면 엽니다.")),
                (viewer, here) -> new SettingsMenu(editing, "§8기본 설정", content.config(), kinds.settings(), here).open(viewer)));
        tiles.add(new Tile(Menu.button(Material.SPYGLASS, "§b빠진 것 확인", List.of("§7목표가 없는 퀘스트, 위치를 정하지 않은 장소처럼", "§7아직 채우지 않은 것을 채팅으로 보여 줍니다.")),
                (viewer, here) -> viewer.performCommand("퀘스트관리 확인")));
        new PagedMenu<Tile>(plugin, "§8퀘스트 관리", back) {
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

    private void openList(Player player, Kind kind, Runnable back) {
        KindMenu[] menu = new KindMenu[1];
        Runnable here = () -> menu[0].show(player);
        boolean quests = kind == kinds.quests();
        menu[0] = new KindMenu(this, kind, quests ? content::questsInOrder : () -> List.copyOf(kind.store().ids()),
                viewer -> {
                    if (quests) createQuest(viewer, null, null, here);
                    else create(viewer, kind, here);
                }, back);
        menu[0].open(player);
    }

    /** 그 인물이 주는 퀘스트만 보여 준다. 여기서 만든 퀘스트는 그 인물이 준다. */
    void openQuestsOf(Player player, String npc, Runnable back) {
        KindMenu[] menu = new KindMenu[1];
        menu[0] = new KindMenu(this, kinds.quests(), () -> content.questsInOrder().stream().filter(id -> {
            ConfigurationSection quest = content.quests().raw(id);
            return quest != null && npc.equals(quest.getString("giver"));
        }).toList(), viewer -> createQuest(viewer, null, npc, () -> menu[0].show(player)), back);
        menu[0].open(player);
    }

    public void openNpc(Player player, String id) {
        open(player, kinds.npcs(), id, null);
    }

    /** 인물을 골라 서 있는 곳에 세우는 창. */
    public void openNpcStand(Player player, Runnable back) {
        guard(player, () -> new NpcStandMenu(this, kinds.npcs(), back).open(player));
    }

    public void openQuest(Player player, String id, Runnable back) {
        open(player, kinds.quests(), id, back);
    }

    void open(Player player, Kind kind, String id, Runnable back) {
        SettingsMenu menu = new SettingsMenu(editing, "§8" + kind.noun() + ": " + label(kind, id), new StoreNode(content, kind.store(), id),
                now -> kind.fields().apply(id, now), back);
        if (kind == kinds.quests()) {
            menu.withAction(Menu.button(Material.LIME_CONCRETE, "§a다음 퀘스트 만들기", NEXT_HELP), viewer -> createQuest(viewer, id, null, () -> menu.show(viewer)));
        }
        menu.open(player);
    }

    // ==========================================
    // 만들기
    // ==========================================

    /** 이름만 물어보고 만든 뒤 고치는 창을 연다. */
    private void create(Player player, Kind kind, Runnable back) {
        ChatPrompt.ask(plugin, player, "새 " + kind.noun() + "의 이름을 입력하세요.", name -> {
            String[] id = new String[1];
            boolean made = guard(player, () -> {
                id[0] = Content.newId(kind.store(), name, kind.fallbackId());
                content.add(kind.store(), id[0], section -> kind.fill().accept(section, name));
            });
            if (made) open(player, kind, id[0], back);
            else run(back);
        }, () -> run(back));
    }

    /** 유저가 서 있는 곳에 인물을 세우거나 옮긴다. 없는 인물이면 만들고, 이름을 다시 고칠 수 있게 창도 연다. */
    public void standNpc(Player player, String name) {
        guard(player, () -> {
            String found = findNpc(name);
            String id = found == null ? addNpc(name) : found;
            placeNpc(player, id);
            if (found == null) open(player, kinds.npcs(), id, null);
        });
    }

    void placeNpc(Player player, String id) {
        guard(player, () -> {
            content.edit(content.npcs(), id, section -> Spot.write(section, "at", player.getLocation(), 1));
            plugin.npcs().tick(); // 1초를 기다리지 않고 바로 보이게 한다
            player.sendMessage("§a[퀘스트] §f" + label(kinds.npcs(), id) + "§a을(를) 여기에 세웠습니다. 웅크리고 우클릭하면 고치는 창이 열립니다.");
            Npc npc = content.npcs().get(id);
            if (npc.visible() != null && !npc.visible().isMet(player)) player.sendMessage("§7보이는 조건이 있는 인물이라, 조건을 만족하지 않는 나에게는 보이지 않습니다.");
        });
    }

    void takeNpcAway(Player player, String id) {
        guard(player, () -> {
            content.edit(content.npcs(), id, section -> section.set("at", null));
            plugin.npcs().tick();
            player.sendMessage("§a[퀘스트] §f" + label(kinds.npcs(), id) + "§a을(를) 치웠습니다.");
        });
    }

    /**
     * 서 있는 곳을 그 인물의 이동 목록에 넣는다. 같은 이름의 도착지가 있으면 자리만 바꾼다.
     *
     * @param text 인물의 이름 뒤에 도착지의 이름. 도착지를 적지 않으면 그곳의 장소나 세계 이름을 쓴다
     */
    public void addWarp(Player player, String text) {
        guard(player, () -> {
            NpcText target = readNpc(text);
            Location here = player.getLocation();
            String name = target.rest().isEmpty() ? placeName(here) : target.rest();
            content.edit(content.npcs(), target.id(), section -> {
                List<Object> warps = Sections.list(section, "warps");
                int index = 0;
                while (index < warps.size() && !(warps.get(index) instanceof Map<?, ?> map && name.equals(map.get("name")))) index++;
                ConfigurationSection warp = index < warps.size() ? Sections.fromMap((Map<?, ?>) warps.get(index)) : Sections.copy(null);
                warp.set("name", name);
                Spot.write(warp, "at", here, 1);
                if (index < warps.size()) warps.set(index, Sections.toMap(warp));
                else warps.add(Sections.toMap(warp));
                section.set("warps", warps);
            });
            int count = content.npcs().get(target.id()).warps().size();
            player.sendMessage("§a[퀘스트] §f" + label(kinds.npcs(), target.id()) + "§a이(가) 보내 주는 곳: §f" + Names.plain(name) + " §7(모두 " + count + "곳"
                    + (count == 1 ? ". 우클릭하면 바로 이동합니다)" : ". 우클릭하면 목록이 나옵니다)"));
        });
    }

    private String placeName(Location location) {
        for (Place place : content.places().all()) if (place.at() != null && place.at().contains(location)) return place.name();
        RpgWorld world = content.worldAt(location);
        return world == null ? "도착지" : world.name();
    }

    /** 인물을 우클릭한 유저에게 콘솔이 할 명령어를 더한다. */
    public void addCommand(Player player, String text) {
        guard(player, () -> {
            NpcText target = readNpc(text);
            String command = target.rest().startsWith("/") ? target.rest().substring(1) : target.rest();
            if (command.isBlank()) throw new IllegalArgumentException("사용법: /퀘스트관리 명령어 <인물> <명령어>. {player}는 우클릭한 유저의 이름으로 바뀝니다.");
            EntryType type = plugin.core().rewardTypes().stream().filter(each -> each.id().equals("command")).findFirst().orElseThrow();
            if (type.permission() != null && !player.hasPermission(type.permission())) throw new IllegalArgumentException("명령어를 넣을 권한이 없습니다.");
            content.edit(content.npcs(), target.id(), section -> {
                List<Object> actions = Sections.list(section, "actions");
                actions.add(Map.of("type", type.id(), "command", command));
                section.set("actions", actions);
            });
            player.sendMessage("§a[퀘스트] §f" + label(kinds.npcs(), target.id()) + "§a을(를) 우클릭하면 콘솔이 실행합니다: §f/" + command);
        });
    }

    /** 인물의 이름과 그 뒤에 적은 글. */
    private record NpcText(String id, String rest) {
    }

    /** 이름에 띄어쓰기가 있을 수 있어서, 앞부분이 맞는 인물 중 이름이 가장 긴 것을 고른다. */
    private NpcText readNpc(String text) {
        NpcText found = null;
        int longest = 0;
        for (String id : content.npcs().ids()) {
            for (String name : List.of(id, label(kinds.npcs(), id))) {
                if (name.length() <= longest || !(text + " ").startsWith(name + " ")) continue;
                longest = name.length();
                found = new NpcText(id, text.substring(name.length()).strip());
            }
        }
        if (found == null) throw new IllegalArgumentException("없는 인물입니다: " + text + ". 먼저 /퀘스트관리 인물 <이름> 으로 세워 주세요.");
        return found;
    }

    /** 항목 이름이나 보이는 이름으로 찾는다. 없으면 null. */
    private String findNpc(String name) {
        return content.npcs().ids().stream().filter(id -> id.equals(name) || label(kinds.npcs(), id).equals(Names.plain(name))).findFirst().orElse(null);
    }

    private String addNpc(String name) {
        String id = Content.newId(content.npcs(), name, kinds.npcs().fallbackId());
        content.add(content.npcs(), id, section -> section.set("name", name));
        return id;
    }

    /**
     * 이름만 물어보고 퀘스트를 만든 뒤 고치는 창을 연다.
     *
     * @param before 앞 퀘스트. 없으면 null
     * @param giver  주는 인물. null이면 앞 퀘스트에서 정한다
     */
    void createQuest(Player player, String before, String giver, Runnable back) {
        String question = before == null ? "새 퀘스트의 이름을 입력하세요." : "'" + content.names().quest(before) + "' 다음에 이어질 퀘스트의 이름을 입력하세요.";
        ChatPrompt.ask(plugin, player, question, name -> createQuest(player, name, before, giver, back), () -> run(back));
    }

    public void createQuest(Player player, String name, String before, String giver, Runnable back) {
        String[] id = new String[1];
        if (guard(player, () -> id[0] = content.createQuest(name, before, giver))) openQuest(player, id[0], back);
        else run(back);
    }

    private static void run(Runnable back) {
        if (back != null) back.run();
    }

    // ==========================================
    // 이름
    // ==========================================

    String label(Kind kind, String id) {
        ConfigurationSection section = kind.store().exists(id) ? kind.store().raw(id) : null;
        return section == null ? id : Names.plain(section.getString("name", id));
    }

    Map<String, String> labels(Collection<String> ids, Function<String, String> name) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String id : ids) result.put(id, name.apply(id));
        return result;
    }

    String giverOf(Quest quest) {
        if (quest.auto()) return "저절로 시작";
        return quest.giver() == null ? "/퀘스트 창에서 받기" : content.names().npc(quest.giver());
    }
}
