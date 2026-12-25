package org.rpg.rpgQuest.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.SettingsMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/** 대사나 설명을 한 줄씩 적는 창. */
final class LinesMenu extends PagedMenu<LinesMenu.Line> {

    private static final int HELP_SLOT = 47;
    private static final int ADD_SLOT = 51;
    private static final String DONE = "끝";

    record Line(int index, String text) {
    }

    private final SettingsMenu owner;
    private final String path;

    /** @param owner 이 글이 들어 있는 항목의 창 */
    LinesMenu(SettingsMenu owner, String title, String path, Runnable back) {
        super(owner.plugin(), title, back);
        this.owner = owner;
        this.path = path;
    }

    @Override
    protected List<Line> entries(Player player) {
        ConfigurationSection now = owner.node().get();
        List<String> lines = now == null ? List.of() : now.getStringList(path);
        return IntStream.range(0, lines.size()).mapToObj(index -> new Line(index, lines.get(index))).toList();
    }

    @Override
    protected ItemStack icon(Player player, Line line) {
        return button(Material.PAPER, "§f" + line.text(), List.of("§e클릭: 고치기 · Q: 지우기", "§8쉬프트+왼쪽/오른쪽: 순서 바꾸기"));
    }

    @Override
    protected void drawExtra(Player player) {
        set(HELP_SLOT, button(Material.BOOK, "§f적는 방법", List.of("§f@ 문이 열린다 §7이름 없이 나오는 설명", "§f@인물 대사 §7다른 인물의 대사. 예: @halvar 왔구나.",
                "§f{player} §7유저 이름", "§f&e §7색")));
        set(ADD_SLOT, button(Material.LIME_CONCRETE, "§a이어서 적기", List.of("§7채팅으로 한 줄씩 적습니다.")));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == ADD_SLOT) write(player);
    }

    /** 끝이라고 할 때까지 계속 받는다. */
    private void write(Player player) {
        Runnable stop = () -> {
            toLastPage();
            show(player);
        };
        ChatPrompt.ask(plugin(), player, "다음 줄을 입력하세요. 다 적었으면 '" + DONE + "'을 입력하세요.", text -> {
            if (text.equals(DONE) || !change(player, lines -> lines.add(text))) {
                stop.run();
                return;
            }
            player.sendMessage("§a+ §f" + text);
            write(player);
        }, stop);
    }

    @Override
    protected void onPick(Player player, Line line, ClickType click) {
        if (Buttons.isDrop(click)) {
            change(player, lines -> lines.remove(find(lines, line)));
        } else if (click.isShiftClick()) {
            change(player, lines -> {
                int from = find(lines, line);
                lines.add(Math.clamp(from + (click.isRightClick() ? 1 : -1), 0, lines.size() - 1), lines.remove(from));
            });
        } else {
            ChatPrompt.ask(plugin(), player, "바꿀 글을 입력하세요. 지금: §7" + line.text(), text -> {
                change(player, lines -> lines.set(find(lines, line), text));
                show(player);
            }, () -> show(player));
            return;
        }
        show(player);
    }

    private static int find(List<String> lines, Line line) {
        if (line.index() >= lines.size() || !lines.get(line.index()).equals(line.text())) {
            throw new IllegalArgumentException("그사이 다른 곳에서 바뀌었습니다. 다시 골라 주세요.");
        }
        return line.index();
    }

    private boolean change(Player player, Consumer<List<String>> change) {
        return Editor.guard(player, () -> owner.node().change(section -> {
            List<String> lines = new ArrayList<>(section.getStringList(path));
            change.accept(lines);
            section.set(path, lines.isEmpty() ? null : lines);
        }));
    }
}
