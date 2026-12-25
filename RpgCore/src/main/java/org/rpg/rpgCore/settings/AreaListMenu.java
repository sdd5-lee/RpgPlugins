package org.rpg.rpgCore.settings;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.Menu;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** {@code {world, from: [x, y, z], to: [x, y, z]}} 구역의 목록. 모서리는 직접 가서 정한다. */
final class AreaListMenu extends ElementListMenu {

    private static final int WALK_SECONDS = 300;
    private static final int HEIGHT_LIMIT = 2048;

    private static final ElementType TYPE = new ElementType("구역", Material.FILLED_MAP,
            AreaListMenu::describe, area -> List.of(), draft -> {
    });

    /** 창에서는 좌표를 하나씩 고친다. */
    private static final List<Field> FIELDS = List.of(new CornerField("첫 번째 모서리", "from"), new CornerField("두 번째 모서리", "to"),
            Fields.integer("from.y", "아래 높이", 0, -HEIGHT_LIMIT, HEIGHT_LIMIT), Fields.integer("to.y", "위 높이", 0, -HEIGHT_LIMIT, HEIGHT_LIMIT));

    AreaListMenu(Editing editing, String title, Node node, String path, Runnable back) {
        super(editing, title, node, path, TYPE, back);
    }

    static String describe(ConfigurationSection area) {
        return area.getString("world") + " (" + point(area, "from") + ") ~ (" + point(area, "to") + ")";
    }

    private static String point(ConfigurationSection area, String key) {
        return String.join(", ", Sections.list(area, key).stream().map(String::valueOf).toList());
    }

    /** 서 있는 곳에서 '확인'을 입력하게 한다. 멀리 걸어가야 할 수 있어서 오래 기다린다. */
    private static void corner(Menu menu, Player player, String name, Consumer<Location> chosen, Runnable cancel) {
        ChatPrompt.ask(menu.plugin(), player, name + "에 서서 '확인'을 입력하세요.", WALK_SECONDS, text -> {
            if (text.equals("확인")) chosen.accept(player.getLocation());
            else cancel.run();
        }, cancel);
    }

    /** 두 모서리에 차례로 가게 한다. 높이는 월드 전체로 한다. */
    private static void measure(Menu menu, Player player, Consumer<Supplier<Map<String, Object>>> measured, Runnable cancel) {
        corner(menu, player, "첫 번째 모서리", first -> corner(menu, player, "두 번째 모서리", second -> measured.accept(() -> {
            if (!first.getWorld().equals(second.getWorld())) throw new IllegalArgumentException("두 모서리는 같은 월드에 있어야 합니다.");
            Map<String, Object> area = new LinkedHashMap<>();
            area.put("world", first.getWorld().getName());
            area.put("from", List.of(first.getBlockX(), first.getWorld().getMinHeight(), first.getBlockZ()));
            area.put("to", List.of(second.getBlockX(), first.getWorld().getMaxHeight(), second.getBlockZ()));
            return area;
        }), cancel), cancel);
    }

    /** 구역이 하나뿐인 항목에서 쓴다. */
    static void openOne(SettingsMenu parent, Player player, String path, String name) {
        Runnable back = parent.returnTo(player);
        if (!parent.node().get().isConfigurationSection(path)) {
            measure(parent, player, area -> parent.change(player, section -> Sections.replace(section, path, Sections.fromMap(area.get()))), back);
            return;
        }
        Node split = new MappedNode(parent.node().entry(path), AreaListMenu::split, AreaListMenu::join);
        new SettingsMenu(parent.editing(), "§8" + name, split, FIELDS, back)
                .withAction(button(Material.LAVA_BUCKET, "§c구역 지우기", List.of("§7다른 월드로 옮길 때도 지우고 다시 정합니다.")),
                        viewer -> parent.change(viewer, section -> section.set(path, null)))
                .open(player);
    }

    @Override
    protected void add(Player player) {
        measure(this, player, area -> change(player, all -> all.add(area.get())), () -> show(player));
    }

    @Override
    protected void edit(Player player, ConfigurationSection now, Node element) {
        Node split = new MappedNode(element, AreaListMenu::split, AreaListMenu::join);
        new SettingsMenu(editing, "§8구역", split, FIELDS, () -> show(player)).open(player);
    }

    private static ConfigurationSection split(ConfigurationSection area) {
        ConfigurationSection result = Sections.copy(null);
        result.set("world", area.getString("world"));
        for (String corner : List.of("from", "to")) {
            List<Object> point = Sections.list(area, corner);
            if (point.size() != 3) throw new IllegalArgumentException("좌표가 잘못 적힌 구역입니다. 지우고 새로 만들어 주세요.");
            result.set(corner + ".x", point.get(0));
            result.set(corner + ".y", point.get(1));
            result.set(corner + ".z", point.get(2));
        }
        return result;
    }

    private static void join(ConfigurationSection area, ConfigurationSection split) {
        area.set("world", split.getString("world"));
        for (String corner : List.of("from", "to")) {
            area.set(corner, List.of(split.get(corner + ".x"), split.get(corner + ".y"), split.get(corner + ".z")));
        }
    }

    private static final class CornerField extends Field {
        private final String name;
        private final String corner;

        private CornerField(String name, String corner) {
            this.name = name;
            this.corner = corner;
        }

        @Override
        protected ItemStack icon(ConfigurationSection now) {
            return Menu.button(Material.LODESTONE, "§f" + name + ": §e" + now.getString("world") + " " + now.get(corner + ".x") + ", " + now.get(corner + ".z"),
                    List.of("§8클릭: 직접 가서 다시 정하기"));
        }

        @Override
        protected void click(SettingsMenu menu, Player player, ClickType click) {
            corner(menu, player, name, at -> menu.change(player, section -> {
                if (!at.getWorld().getName().equals(section.getString("world"))) {
                    throw new IllegalArgumentException("구역과 다른 월드입니다. 다른 월드의 구역은 새로 만들어 주세요.");
                }
                section.set(corner + ".x", at.getBlockX());
                section.set(corner + ".z", at.getBlockZ());
            }), menu.returnTo(player));
        }
    }
}
