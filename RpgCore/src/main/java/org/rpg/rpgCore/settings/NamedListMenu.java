package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** 상점이나 랜덤상자처럼 모듈이 스스로 저장하는 것들의 목록 창. 설정 파일의 항목이면 {@link SectionListMenu}를 쓴다. */
public final class NamedListMenu extends PagedMenu<String> {

    private static final int ADD_SLOT = 51;

    /** 목록에 보여 줄 것. 만들거나 지울 수 없으면 {@link IllegalArgumentException}을 던진다. */
    public interface Source {

        String noun();

        Material icon();

        Collection<String> names();

        /** 버튼에 보여 줄 지금 내용. */
        List<String> describe(String name);

        void create(String name);

        void delete(String name);

        /** 지울지 물을 때 보여 줄 설명. */
        List<String> deleteWarning();

        /** @param back 목록으로 돌아가는 일 */
        void edit(Player player, String name, Runnable back);

        /** 쉬프트+클릭으로 하는 일의 이름. 없으면 null. */
        default String extra() {
            return null;
        }

        default void onExtra(Player player, String name, Runnable back) {
        }
    }

    private final Editing editing;
    private final Source source;

    public NamedListMenu(Editing editing, String title, Source source, Runnable back) {
        super(editing.plugin(), title, back);
        this.editing = editing;
        this.source = source;
    }

    @Override
    protected List<String> entries(Player player) {
        return List.copyOf(source.names());
    }

    @Override
    protected ItemStack icon(Player player, String name) {
        String extra = source.extra() == null ? "" : " · 쉬프트+클릭: " + source.extra();
        return Icons.with(button(source.icon(), "§b" + name, source.describe(name)), "§e클릭: 고치기" + extra + " · Q: 지우기");
    }

    @Override
    protected void drawExtra(Player player) {
        set(ADD_SLOT, button(Material.LIME_CONCRETE, "§a새로 만들기", List.of("§7이름을 채팅으로 입력합니다.")));
    }

    @Override
    protected void onPick(Player player, String name, ClickType click) {
        if (!editing.checks(player)) return;
        if (!source.names().contains(name)) refresh(player);
        else if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) remove(player, name);
        else if (click.isShiftClick() && source.extra() != null) editing.run(player, () -> source.onExtra(player, name, () -> show(player)));
        else source.edit(player, name, () -> show(player));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == ADD_SLOT) ask(editing, player, "새 " + source.noun() + "의 이름을 입력하세요.", source::create, name -> source.edit(player, name, () -> show(player)), () -> show(player));
    }

    /**
     * 새 이름을 채팅으로 물어 만든다.
     *
     * @param made 만든 뒤에 할 일
     * @param back 그만두거나 만들지 못했을 때 할 일
     */
    public static void ask(Editing editing, Player player, String question, Consumer<String> create,
                           Consumer<String> made, Runnable back) {
        ChatPrompt.ask(editing.plugin(), player, question + " 띄어쓰기와 점은 쓸 수 없습니다.", name -> {
            boolean done = editing.run(player, () -> {
                if (!SectionListMenu.ID.matcher(name).matches()) throw new IllegalArgumentException("이름에는 글자, 숫자, -, _만 쓸 수 있습니다.");
                create.accept(name);
            });
            if (done) made.accept(name);
            else back.run();
        }, back);
    }

    private void remove(Player player, String name) {
        new ConfirmMenu(plugin(), "§8" + name, "§c" + source.noun() + " " + name + "을(를) 지울까요?", source.deleteWarning(), () -> {
            editing.run(player, () -> source.delete(name));
            show(player);
        }, () -> show(player)).open(player);
    }
}
