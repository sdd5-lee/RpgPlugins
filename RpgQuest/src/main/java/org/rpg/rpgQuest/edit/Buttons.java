package org.rpg.rpgQuest.edit;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.EntryKind;
import org.rpg.rpgCore.settings.EntryListMenu;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgQuest.content.Spot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/** RpgCore의 {@link Fields}에 없는 칸. */
final class Buttons {

    interface Action {
        void run(SettingsMenu menu, Player player, ClickType click);
    }

    private Buttons() {
    }

    static boolean isDrop(ClickType click) {
        return click == ClickType.DROP || click == ClickType.CONTROL_DROP;
    }

    /** @param line 목록에 보여 줄 한 줄. null을 돌려주면 보여 주지 않는다 */
    static Field of(Material icon, String name, Function<ConfigurationSection, List<String>> lore, Function<ConfigurationSection, String> line, Action action) {
        return new Field() {
            @Override
            protected ItemStack icon(ConfigurationSection now) {
                return Menu.button(icon, name, lore.apply(now));
            }

            @Override
            protected String describe(ConfigurationSection now) {
                return line.apply(now);
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                action.run(menu, player, click);
            }
        };
    }

    static Field of(Material icon, String name, List<String> lore, Action action) {
        return of(icon, name, now -> lore, now -> null, action);
    }

    // ==========================================
    // 대사
    // ==========================================

    /** 한 줄씩 적고, 고치고, 순서를 바꾸는 글. */
    static Field lines(Material icon, String path, String name, String... help) {
        return of(icon, "§b" + name, now -> {
            List<String> lore = new ArrayList<>();
            for (String line : help) lore.add("§7" + line);
            List<String> lines = now.getStringList(path);
            if (lines.isEmpty()) lore.add("§8아직 없습니다.");
            lines.forEach(line -> lore.add("§f" + line));
            lore.add("§e클릭하면 한 줄씩 적습니다.");
            return lore;
        }, now -> now.getStringList(path).isEmpty() ? null : "§7" + name + ": §f" + now.getStringList(path).size() + "줄",
                (menu, player, click) -> new LinesMenu(menu, "§8" + name, path, menu.returnTo(player)).open(player));
    }

    // ==========================================
    // 위치
    // ==========================================

    /** 서 있는 곳으로 정하는 위치. */
    static Field spot(String path, String name, double radius, String... help) {
        return spot(Material.LODESTONE, path, name, radius, "§c아직 정하지 않았습니다", now -> true, help);
    }

    /** 정하지 않아도 되는 위치. 정했을 때만 목록에 나온다. */
    static Field optionalSpot(Material icon, String path, String name, String... help) {
        return spot(icon, path, name, 1, "§8없음", now -> now.contains(path), help);
    }

    private static Field spot(Material icon, String path, String name, double radius, String none, Predicate<ConfigurationSection> listed, String... help) {
        return of(icon, "§b" + name, now -> {
            List<String> lore = new ArrayList<>();
            for (String line : help) lore.add("§7" + line);
            lore.add(describe(now, path, none));
            lore.add("§e클릭: 지금 서 있는 곳으로 정하기");
            lore.add("§8오른쪽 클릭: 그곳으로 가기 · Q: 지우기");
            return lore;
        }, now -> listed.test(now) ? "§7" + name + ": " + describe(now, path, none) : null, (menu, player, click) -> {
            if (isDrop(click)) {
                menu.change(player, section -> section.set(path, null));
            } else if (click.isRightClick()) {
                Spot spot = Spot.read(menu.node().get(), path, radius);
                Location location = spot == null ? null : spot.toLocation();
                if (location == null) throw new IllegalArgumentException("아직 갈 수 없는 위치입니다.");
                player.closeInventory();
                player.teleport(location);
            } else {
                Location here = player.getLocation();
                menu.change(player, section -> Spot.write(section, path, here, section.getDouble(path + ".radius", radius)));
            }
        });
    }

    private static String describe(ConfigurationSection now, String path, String none) {
        try {
            Spot spot = Spot.read(now, path, 1);
            return spot == null ? none : "§f" + spot.describe();
        } catch (IllegalArgumentException e) {
            return "§c" + e.getMessage();
        }
    }

    // ==========================================
    // 조건 하나
    // ==========================================

    static Field condition(String path, String name, String... help) {
        return of(Material.TRIPWIRE_HOOK, "§b" + name, now -> {
            List<String> lore = new ArrayList<>();
            for (String line : help) lore.add("§7" + line);
            Map<String, Object> condition = map(now, path);
            lore.add(condition == null ? "§c골라 주세요" : "§f" + condition);
            lore.add("§e클릭하면 엽니다.");
            return lore;
        }, now -> map(now, path) == null ? "§c조건을 골라 주세요" : null, (menu, player, click) -> new EntryListMenu(menu.editing(), EntryKind.CONDITION, "§8" + name,
                () -> {
                    Map<String, Object> condition = map(menu.node().get(), path);
                    return condition == null ? List.of() : List.of(condition);
                }, next -> {
                    if (next.size() > 1) throw new IllegalArgumentException("조건은 하나만 넣을 수 있습니다. 더 필요하면 목표를 하나 더 만들어 주세요.");
                    menu.node().change(section -> section.set(path, next.isEmpty() ? null : next.getFirst()));
                }, menu.returnTo(player)).open(player));
    }

    /** 적지 않았으면 null. */
    private static Map<String, Object> map(ConfigurationSection now, String path) {
        if (now == null) return null;
        Object value = now.get(path);
        if (value instanceof ConfigurationSection section) return Sections.toMap(section);
        return value instanceof Map<?, ?> map ? Sections.toMap(Sections.fromMap(map)) : null;
    }
}
