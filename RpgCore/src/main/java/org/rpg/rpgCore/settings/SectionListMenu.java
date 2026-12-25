package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** 이름을 붙여 여러 개 넣는 항목의 목록. */
public final class SectionListMenu extends PagedMenu<String> {

    private static final int ADD_SLOT = 51;
    /** 점은 설정 파일에서 아래 항목을 가리키는 데 쓰므로 뺀다. */
    static final Pattern ID = Pattern.compile("[\\p{L}\\p{N}_-]+");

    private final Editing editing;
    private final Node node;
    private final SectionType type;

    public SectionListMenu(Editing editing, String title, Node node, SectionType type, Runnable back) {
        super(editing.plugin(), title, back);
        this.editing = editing;
        this.node = node;
        this.type = type;
    }

    @Override
    protected List<String> entries(Player player) {
        ConfigurationSection now = node.get();
        return now == null ? List.of() : now.getKeys(false).stream().filter(now::isConfigurationSection).toList();
    }

    @Override
    protected ItemStack icon(Player player, String id) {
        ItemStack icon = type.icon().apply(id, node.get().getConfigurationSection(id));
        return Icons.with(icon, "§8" + id, "§e클릭: 고치기" + (type.template() == null ? "" : " · 쉬프트+클릭: 복사 · Q: 지우기"));
    }

    @Override
    protected void drawExtra(Player player) {
        if (type.template() != null) set(ADD_SLOT, button(Material.LIME_CONCRETE, "§a새로 만들기", List.of("§7이름을 채팅으로 입력합니다.")));
    }

    @Override
    protected void onPick(Player player, String id, ClickType click) {
        if (type.template() != null && (click == ClickType.DROP || click == ClickType.CONTROL_DROP)) remove(player, id);
        else if (type.template() != null && click.isShiftClick()) copy(player, id);
        else edit(player, id);
    }

    private void edit(Player player, String id) {
        edit(player, editing, node, type, id, () -> show(player));
    }

    /** 목록을 거치지 않고 항목 하나를 고치는 창을 연다. */
    public static void edit(Player player, Editing editing, Node node, SectionType type, String id, Runnable back) {
        Node entry = node.entry(id);
        ConfigurationSection now = entry.get();
        Editing guarded = now == null ? editing : editing.with(type.permission().apply(now));
        if (guarded.checks(player)) new SettingsMenu(guarded, "§8" + type.noun() + ": " + id, entry, type.fields(), back).open(player);
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == ADD_SLOT && type.template() != null) create(player, "새 " + type.noun() + "의 이름을 입력하세요.", type.template());
    }

    private void copy(Player player, String id) {
        ConfigurationSection source = node.entry(id).get();
        if (source == null) refresh(player);
        else if (editing.with(type.permission().apply(source)).checks(player)) create(player, id + "을(를) 복사해 만들 " + type.noun() + "의 이름을 입력하세요.", draft ->
                source.getKeys(false).forEach(key -> draft.set(key, source.get(key))));
    }

    private void create(Player player, String question, Consumer<ConfigurationSection> fill) {
        ChatPrompt.ask(plugin(), player, question + " 띄어쓰기와 점은 쓸 수 없습니다.", id -> {
            boolean made = editing.run(player, () -> {
                if (!ID.matcher(id).matches()) throw new IllegalArgumentException("이름에는 글자, 숫자, -, _만 쓸 수 있습니다.");
                type.check().accept(id);
                node.change(section -> {
                    if (section.contains(id)) throw new IllegalArgumentException("이미 있는 이름입니다: " + id);
                    ConfigurationSection draft = Sections.copy(null);
                    fill.accept(draft);
                    Sections.replace(section, id, draft);
                });
            });
            if (made) edit(player, id);
            else show(player);
        }, () -> show(player));
    }

    private void remove(Player player, String id) {
        new ConfirmMenu(plugin(), "§8" + id, "§c" + type.noun() + " " + id + "을(를) 지울까요?", type.warning(), () -> {
            editing.run(player, () -> node.change(section -> section.set(id, null)));
            show(player);
        }, () -> show(player)).open(player);
    }
}
