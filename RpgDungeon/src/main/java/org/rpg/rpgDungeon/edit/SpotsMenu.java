package org.rpg.rpgDungeon.edit;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgDungeon.content.Point;
import org.rpg.rpgDungeon.content.Room;

import java.util.ArrayList;
import java.util.List;

/** 방의 자리들. 기믹과 퍼즐이 이름으로 찾아 쓴다. */
final class SpotsMenu extends PagedMenu<String> {

    private static final int CREATE_SLOT = 51;
    private static final String SPOTS = "spots";

    private final SettingsMenu room;

    /** @param room 방을 고치는 창 */
    SpotsMenu(SettingsMenu room, Runnable back) {
        super(room.plugin(), "§8기믹과 퍼즐의 자리", back);
        this.room = room;
    }

    @Override
    protected List<String> entries(Player player) {
        ConfigurationSection now = room.node().get();
        ConfigurationSection spots = now == null ? null : now.getConfigurationSection(SPOTS);
        return spots == null ? List.of() : List.copyOf(spots.getKeys(false));
    }

    @Override
    protected ItemStack icon(Player player, String name) {
        return button(Material.LODESTONE, "§b" + name, List.of("§f" + points(name).size() + "곳", "§e클릭: 자리 고치기 · Q: 지우기"));
    }

    private List<Object> points(String name) {
        ConfigurationSection now = room.node().get();
        return now == null ? List.of() : Sections.list(now, SPOTS + "." + name);
    }

    /** @param points null이면 이름째 지운다 */
    private void write(String name, List<?> points) {
        room.node().change(section -> section.set(SPOTS + "." + name, points));
    }

    @Override
    protected void drawExtra(Player player) {
        set(CREATE_SLOT, button(Material.LIME_CONCRETE, "§a새로 만들기", List.of("§7기믹이나 퍼즐의 spots에 적을 이름을 입력합니다.", "§7영어로 적습니다. 예: runes")));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot != CREATE_SLOT) return;
        ChatPrompt.ask(plugin(), player, "자리의 이름을 영어로 입력하세요. 예: runes", name -> {
            Editor.guard(player, () -> {
                if (!name.matches("[a-z][a-z0-9_-]*")) throw new IllegalArgumentException("이름은 영어 소문자로 시작하고 영어 소문자, 숫자, _, -만 쓸 수 있습니다.");
                if (entries(player).contains(name)) throw new IllegalArgumentException("이미 있는 이름입니다: " + name);
                write(name, List.of());
            });
            show(player);
        }, () -> show(player));
    }

    @Override
    protected void onPick(Player player, String name, ClickType click) {
        if (Buttons.isDrop(click)) {
            Editor.guard(player, () -> write(name, null));
            refresh(player);
        } else {
            new PointsMenu(name, () -> show(player)).open(player);
        }
    }

    /** 이름 하나에 들어 있는 자리들. */
    private final class PointsMenu extends PagedMenu<Integer> {

        private static final int HERE_SLOT = 50;
        private static final int BLOCK_SLOT = 51;
        private static final int REACH = 8;

        private final String name;

        private PointsMenu(String name, Runnable back) {
            super(room.plugin(), "§8자리: " + name, back);
            this.name = name;
        }

        @Override
        protected List<Integer> entries(Player player) {
            List<Integer> result = new ArrayList<>();
            for (int i = 0; i < points(name).size(); i++) result.add(i);
            return result;
        }

        @Override
        protected ItemStack icon(Player player, Integer index) {
            return button(Material.LODESTONE, "§f" + (index + 1) + "번째", List.of("§f" + read(index).describe(), "§e클릭: 그곳으로 가기 · Q: 지우기"));
        }

        private Point read(int index) {
            List<?> raw = (List<?>) points(name).get(index);
            return new Point(number(raw, 0), number(raw, 1), number(raw, 2), 0, 0);
        }

        private static double number(List<?> raw, int index) {
            return ((Number) raw.get(index)).doubleValue();
        }

        @Override
        protected void drawExtra(Player player) {
            set(HERE_SLOT, button(Material.LEATHER_BOOTS, "§a서 있는 곳 더하기", List.of("§7서거나 나르는 자리에 씁니다.")));
            set(BLOCK_SLOT, button(Material.STONE_BUTTON, "§a바라보는 블록 더하기", List.of("§7누르는 장치에 씁니다.")));
        }

        @Override
        protected void onExtra(Player player, int slot, ClickType click) {
            Editor.guard(player, () -> {
                if (slot == HERE_SLOT) {
                    add(player.getLocation());
                } else if (slot == BLOCK_SLOT) {
                    Block block = player.getTargetBlockExact(REACH);
                    if (block == null) throw new IllegalArgumentException("가까운 블록을 바라본 채로 눌러 주세요.");
                    add(block.getLocation());
                }
            });
            refresh(player);
        }

        private void add(Location place) {
            Room.requireInside(room.node().get(), place);
            List<Object> next = new ArrayList<>(points(name));
            next.add(Point.of(place).toList());
            write(name, next);
        }

        @Override
        protected void onPick(Player player, Integer index, ClickType click) {
            if (index >= points(name).size()) {
                refresh(player);
            } else if (Buttons.isDrop(click)) {
                List<Object> next = new ArrayList<>(points(name));
                next.remove((int) index);
                Editor.guard(player, () -> write(name, next));
                refresh(player);
            } else {
                Editor.guard(player, () -> Buttons.visit(player, Buttons.areaWorld(room.node().get()), read(index)));
            }
        }
    }
}
