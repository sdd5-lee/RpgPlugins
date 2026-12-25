package org.rpg.rpgDungeon.edit;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgDungeon.content.Point;
import org.rpg.rpgDungeon.content.Room;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** RpgCore의 {@link Fields}에 없는 칸. */
final class Buttons {

    /** 막힌 자리에서 위로 올라가 볼 높이. */
    private static final int CLIMB = 8;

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

    /** 종류에 따라 칸이 달라지는 묶음. Q를 누르면 묶음을 통째로 지운다. */
    static Field page(Material icon, String path, String name, Function<ConfigurationSection, List<Field>> fields, String... help) {
        return of(icon, "§b" + name, now -> {
            List<String> lore = new ArrayList<>();
            for (String line : help) lore.add("§7" + line);
            ConfigurationSection inside = Sections.copy(now.getConfigurationSection(path));
            if (inside.getKeys(false).isEmpty()) lore.add("§8없음");
            else lore.addAll(Fields.summary(fields.apply(inside), inside));
            lore.add("§e클릭하면 엽니다. §8Q: 없애기");
            return lore;
        }, now -> null, (menu, player, click) -> {
            Runnable back = menu.returnTo(player);
            if (isDrop(click)) new ConfirmMenu(menu.plugin(), "§8" + name + " 없애기", "§c" + name + "을(를) 없앨까요?", List.of("§7안에 적은 값이 모두 지워집니다."),
                    () -> menu.change(player, section -> section.set(path, null)), back).open(player);
            else new SettingsMenu(menu.editing(), "§8" + name, menu.node().child(path), fields, back).open(player);
        });
    }

    /** 정하지 않아도 되는 블록. */
    static Field block(String path, String name, String... help) {
        Function<ConfigurationSection, String> text = now -> now.getString(path, "").isEmpty() ? "§8없음" : "§f" + now.getString(path);
        return new Field() {
            @Override
            protected ItemStack icon(ConfigurationSection now) {
                Material material = Material.matchMaterial(now.getString(path, ""));
                List<String> lore = new ArrayList<>(List.of(text.apply(now)));
                for (String line : help) lore.add("§7" + line);
                lore.add("§e클릭: 아래 인벤토리에서 고르기 §8· F: 비우기");
                return Menu.button(material == null || !material.isItem() ? Material.GRAY_STAINED_GLASS : material, "§b" + name, lore);
            }

            @Override
            protected String describe(ConfigurationSection now) {
                return "§7" + name + ": " + text.apply(now);
            }

            @Override
            protected void click(SettingsMenu menu, Player player, ClickType click) {
                if (click == ClickType.SWAP_OFFHAND) menu.change(player, section -> section.set(path, null));
                else menu.pick(player, item -> menu.node().change(section -> section.set(path, item.getType().name())));
            }
        };
    }

    /** {@code [작은 수, 큰 수]} */
    static Field range(Material icon, String path, String name, String unit, int low, int high, String... help) {
        Function<ConfigurationSection, String> text = now -> {
            List<Integer> values = now.getIntegerList(path);
            int from = values.isEmpty() ? low : values.getFirst();
            int to = values.isEmpty() ? high : values.getLast();
            return (from == to ? from : from + "~" + to) + unit;
        };
        return of(icon, "§b" + name, now -> {
            List<String> lore = new ArrayList<>();
            for (String line : help) lore.add("§7" + line);
            lore.add("§f" + text.apply(now));
            lore.add("§e클릭하고 채팅에 두 수를 입력합니다. 예: 4 8");
            return lore;
        }, now -> "§7" + name + ": §f" + text.apply(now), (menu, player, click) -> menu.ask(player, name + "의 작은 수와 큰 수를 입력하세요. 예: 4 8", answer -> {
            String[] words = answer.trim().split("[\\s~,]+");
            if (words.length > 2 || !answer.trim().matches("\\d{1,6}([\\s~,]+\\d{1,6})?")) throw new IllegalArgumentException("숫자 두 개를 입력해 주세요. 예: 4 8");
            int from = Integer.parseInt(words[0]);
            int to = Integer.parseInt(words[words.length - 1]);
            menu.node().change(section -> section.set(path, List.of(from, to)));
        }));
    }

    // ==========================================
    // 위치
    // ==========================================

    /** 월드까지 적는 위치. 입구에 쓴다. */
    static Field gate(String path, String name, String... help) {
        return spot(path, name, now -> now.getString(path + ".world", ""), true, help);
    }

    /** 방의 구역 안에 있는 위치. 월드는 구역에 적힌 것을 쓴다. */
    static Field point(String path, String name, String... help) {
        return spot(path, name, Buttons::areaWorld, false, help);
    }

    /** 구역을 정하지 않았으면 빈 글자. */
    static String areaWorld(ConfigurationSection room) {
        return room.getString("area.world", "");
    }

    private static Field spot(String path, String name, Function<ConfigurationSection, String> world, boolean writesWorld, String... help) {
        return of(Material.LODESTONE, "§b" + name, now -> {
            List<String> lore = new ArrayList<>();
            for (String line : help) lore.add("§7" + line);
            lore.add(describe(now, path));
            lore.add("§e클릭: 지금 서 있는 곳으로 정하기");
            lore.add("§8오른쪽 클릭: 그곳으로 가기 · F: 지우기");
            return lore;
        }, now -> "§7" + name + ": " + describe(now, path), (menu, player, click) -> {
            if (click == ClickType.SWAP_OFFHAND) {
                menu.change(player, section -> section.set(path, null));
            } else if (click.isRightClick()) {
                ConfigurationSection now = menu.node().get();
                ConfigurationSection at = now == null ? null : now.getConfigurationSection(path);
                if (at == null) throw new IllegalArgumentException("아직 정하지 않았습니다.");
                visit(player, world.apply(now), new Point(at.getDouble("x"), at.getDouble("y"), at.getDouble("z"), (float) at.getDouble("yaw"), (float) at.getDouble("pitch")));
            } else {
                Location here = player.getLocation();
                if (!writesWorld) Room.requireInside(menu.node().get(), here);
                menu.change(player, section -> {
                    section.set(path, null);
                    ConfigurationSection at = section.createSection(path);
                    if (writesWorld) at.set("world", here.getWorld().getName());
                    Point.of(here).toMap().forEach(at::set);
                });
            }
        });
    }

    static void visit(Player player, String worldName, Point point) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) throw new IllegalArgumentException("없는 월드입니다: " + worldName);
        Location place = new Location(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        // 누르는 장치의 자리는 블록 속이라 그 위에 세운다
        for (int i = 0; i < CLIMB && !place.getBlock().isPassable(); i++) place.add(0, 1, 0);
        player.closeInventory();
        player.teleport(place);
    }

    private static String describe(ConfigurationSection now, String path) {
        ConfigurationSection at = now.getConfigurationSection(path);
        if (at == null) return "§c아직 정하지 않았습니다";
        return "§f" + (int) Math.floor(at.getDouble("x")) + ", " + (int) Math.floor(at.getDouble("y")) + ", " + (int) Math.floor(at.getDouble("z"));
    }
}
