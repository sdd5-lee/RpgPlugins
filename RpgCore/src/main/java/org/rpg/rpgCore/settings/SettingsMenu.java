package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** 설정의 한 부분을 고치는 창. 바꿀 때마다 바로 저장하고 적용한다. */
public final class SettingsMenu extends PagedMenu<Field> {

    private static final int HINT_SLOT = 47;
    private static final int ACTION_SLOT = 51;

    private final Editing editing;
    private final Node node;
    private final Function<ConfigurationSection, List<Field>> fields;
    private ItemStack actionIcon;
    private Consumer<Player> action;
    /** 아래 인벤토리에서 아이템을 고르기를 기다리는 중이면 고른 뒤에 할 일. */
    private Consumer<ItemStack> picking;

    public SettingsMenu(Editing editing, String title, Node node, List<Field> fields, Runnable back) {
        this(editing, title, node, now -> fields, back);
    }

    /** @param fields 지금 값에 따라 보여 줄 칸이 달라질 때 */
    public SettingsMenu(Editing editing, String title, Node node, Function<ConfigurationSection, List<Field>> fields, Runnable back) {
        super(editing.plugin(), title, back);
        this.editing = editing;
        this.node = node;
        this.fields = fields;
    }

    /** 맨 아랫줄에 버튼을 하나 더 둔다. */
    public SettingsMenu withAction(ItemStack icon, Consumer<Player> action) {
        this.actionIcon = icon;
        this.action = action;
        return this;
    }

    public Editing editing() {
        return editing;
    }

    public Node node() {
        return node;
    }

    @Override
    protected List<Field> entries(Player player) {
        ConfigurationSection now = node.get();
        return now == null ? List.of() : fields.apply(now);
    }

    @Override
    protected ItemStack icon(Player player, Field field) {
        return field.icon(node.get());
    }

    @Override
    protected void drawExtra(Player player) {
        if (node.get() == null) set(22, button(Material.BARRIER, "§c그사이 지워졌거나 바뀐 항목입니다.", List.of("§7뒤로 가서 다시 골라 주세요.")));
        else if (picking != null) set(HINT_SLOT, button(Material.HOPPER, "§e아래 인벤토리에서 아이템을 클릭하세요.", List.of("§7아이템은 사라지지 않습니다.")));
        if (actionIcon != null) set(ACTION_SLOT, actionIcon);
    }

    @Override
    protected void onPick(Player player, Field field, ClickType click) {
        picking = null;
        if (node.get() == null) refresh(player);
        else guard(player, () -> field.click(this, player, click));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == ACTION_SLOT && action != null) guard(player, () -> action.accept(player));
    }

    @Override
    protected void onOwnClick(Player player, int slot, ClickType click) {
        ItemStack item = player.getInventory().getItem(slot);
        if (picking == null || item == null || item.getType().isAir()) return;
        Consumer<ItemStack> chosen = picking;
        picking = null;
        ItemStack copy = item.clone();
        attempt(player, () -> chosen.accept(copy));
    }

    // ==========================================
    // 칸에서 쓰는 것
    // ==========================================

    /** 권한을 확인하고, 규칙에 맞지 않는 값이면 이유를 알린다. */
    static boolean guard(Editing editing, Player player, Runnable change) {
        if (!editing.allows(player)) {
            player.sendMessage("§c[설정] 고칠 권한이 없습니다.");
            return false;
        }
        try {
            change.run();
            return true;
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c[설정] " + e.getMessage());
            return false;
        }
    }

    private void guard(Player player, Runnable change) {
        guard(editing, player, change);
    }

    /** 바꾸고 이 창을 다시 보여 준다. */
    public void attempt(Player player, Runnable change) {
        guard(player, change);
        show(player);
    }

    public void change(Player player, Consumer<ConfigurationSection> edit) {
        attempt(player, () -> node.change(edit));
    }

    /** 종류를 바꾼다. 새 종류에 꼭 필요한 값이 없으면 함께 넣는다. */
    void changeKind(Player player, Consumer<ConfigurationSection> edit) {
        change(player, section -> {
            edit.accept(section);
            fields.apply(section).forEach(field -> field.complete(section));
        });
    }

    /** 채팅으로 물어보고 이 창으로 돌아온다. */
    public void ask(Player player, String question, Consumer<String> answer) {
        ChatPrompt.ask(plugin(), player, question, text -> attempt(player, () -> answer.accept(text)), () -> show(player));
    }

    /** 아래 인벤토리에서 아이템 하나를 고르게 한다. 아이템은 옮기지 않는다. */
    public void pick(Player player, Consumer<ItemStack> chosen) {
        picking = chosen;
        show(player);
    }

    /** 이 칸에서 여는 다음 창의 뒤로 버튼. */
    public Runnable returnTo(Player player) {
        return () -> show(player);
    }
}
