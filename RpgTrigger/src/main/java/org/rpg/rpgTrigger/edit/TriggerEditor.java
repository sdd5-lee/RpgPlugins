package org.rpg.rpgTrigger.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Node;
import org.rpg.rpgCore.settings.SectionListMenu;
import org.rpg.rpgCore.settings.SectionType;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgTrigger.RpgTrigger;
import org.rpg.rpgTrigger.content.Actions;
import org.rpg.rpgTrigger.content.Area;
import org.rpg.rpgTrigger.content.BlockSpot;
import org.rpg.rpgTrigger.content.Kind;
import org.rpg.rpgTrigger.content.Triggers;
import org.rpg.rpgTrigger.run.AreaWand;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 트리거를 게임 안에서 만들고 고치는 창과, 명령어 한 줄로 만드는 일. */
public final class TriggerEditor {

    private static final String ACTIONS = "actions";
    private static final String AREA = "area";

    private final RpgTrigger plugin;
    private final RpgCoreApi core;
    private final Actions actions;
    private final ConfigFile file;
    private final AreaWand wand;
    private final Editing editing;
    private final Map<Kind, SectionType> types = new EnumMap<>(Kind.class);

    public TriggerEditor(RpgTrigger plugin, RpgCoreApi core, Actions actions, ConfigFile file, AreaWand wand) {
        this.plugin = plugin;
        this.core = core;
        this.actions = actions;
        this.file = file;
        this.wand = wand;
        this.editing = new Editing(plugin, core, RpgTrigger.PERMISSION);
        types.put(Kind.COMMAND, type(Kind.COMMAND, Material.COMMAND_BLOCK, List.of(
                Fields.texts("aliases", "다른 이름", "이 이름으로도 쓸 수 있습니다."),
                Fields.text("usage", "쓰는 법 안내", "", "{1}처럼 값이 필요한 명령어에서", "값을 적지 않았을 때 보여 줍니다."))));
        types.put(Kind.CLICK, type(Kind.CLICK, Material.STONE_BUTTON, List.of(
                Fields.button(Material.STONE, "누를 블록", TriggerEditor::describeBlocks,
                        (menu, player) -> new BlockListMenu(menu.editing(), menu.node(), menu.returnTo(player)).open(player), "여러 블록에 붙일 수 있습니다."),
                Fields.choice("click", "누르는 방법", "right", () -> Fields.options("right", "우클릭", "left", "좌클릭", "both", "둘 다")),
                Fields.toggle("keep-use", "블록도 원래대로 쓰기", false, "켜면 문이 열리고 버튼도 눌립니다."))));
        types.put(Kind.AREA, type(Kind.AREA, Material.FILLED_MAP, List.of(
                Fields.area(AREA, "구역", "여기서 정하면 높이는 월드 전체입니다.", "구역 완드로 고르면 그 높이만 정합니다."))));
    }

    // ==========================================
    // 창
    // ==========================================

    public SettingsPage page() {
        List<Field> fields = new ArrayList<>();
        fields.add(list(Kind.COMMAND, "새 명령어를 만듭니다. 한글도 됩니다."));
        fields.add(list(Kind.CLICK, "블록을 누르면 움직입니다."));
        fields.add(list(Kind.AREA, "구역에 들어가면 움직입니다."));
        fields.add(Fields.link("구역 완드 받기", Material.BREEZE_ROD, (player, back) -> {
            giveWand(player);
            back.run();
        }, "구역의 두 모서리를 고릅니다."));
        return SettingsPage.of(plugin, core, "트리거", Material.COMMAND_BLOCK, RpgTrigger.PERMISSION, file, fields, "새 명령어, 블록 클릭, 구역에 할 일 붙이기");
    }

    private Field list(Kind kind, String help) {
        SectionType type = types.get(kind);
        return Fields.entries(kind.key(), kind.label() + " 트리거", icon(kind), type, help);
    }

    private static Material icon(Kind kind) {
        return switch (kind) {
            case COMMAND -> Material.COMMAND_BLOCK;
            case CLICK -> Material.STONE_BUTTON;
            case AREA -> Material.FILLED_MAP;
        };
    }

    private SectionType type(Kind kind, Material icon, List<Field> special) {
        List<Field> fields = new ArrayList<>();
        fields.add(Fields.typedList(ACTIONS, "할 일", Material.REDSTONE, "할 일", actions::types, "위에서부터 차례로 합니다."));
        fields.addAll(special);
        fields.add(Fields.conditions("conditions", "조건", "모두 만족해야 움직입니다."));
        fields.add(Fields.text("denied", "조건이 안 맞을 때의 안내", Triggers.DEFAULT_DENIED, "{reason}은 모자란 조건입니다.", "비우면 아무 말도 하지 않습니다."));
        fields.add(Fields.integer("cooldown", "다시 쓰기까지의 시간(초)", 0, 0, Triggers.MAX_COOLDOWN, "유저마다 따로 셉니다."));
        fields.add(Fields.toggle("once", "유저마다 한 번만", false, "보물이나 첫 방문 선물에 씁니다."));
        fields.add(Fields.toggle("enabled", "켜기", true));
        String slash = kind == Kind.COMMAND ? "/" : "";
        return new SectionType(kind.label() + " 트리거", (id, now) -> {
            boolean on = now.getBoolean("enabled", true);
            return Menu.button(on ? icon : Material.GRAY_DYE, (on ? "§b" : "§7(꺼짐) ") + slash + id, Fields.summary(fields, now));
        }, fields, draft -> draft.set("cooldown", 0), "§7되돌릴 수 없습니다.").guarded(actions::permission);
    }

    private static List<String> describeBlocks(ConfigurationSection now) {
        int count = Sections.list(now, BlockListMenu.PATH).size();
        return List.of(count == 0 ? "§c아직 정하지 않았습니다" : "§f" + count + "개");
    }

    /** 트리거 하나를 고치는 창. */
    public void open(Player player, Kind kind, String id) {
        requireExists(kind, id);
        SectionListMenu.edit(player, editing, node(kind), types.get(kind), id, null);
    }

    public void giveWand(Player player) {
        core.giveItems(player, List.of(wand.create()), "트리거");
        player.sendMessage("§a[트리거] 구역 완드로 블록을 좌클릭하면 첫 번째, 우클릭하면 두 번째 모서리입니다.");
    }

    // ==========================================
    // 명령어 한 줄로 만들기
    // ==========================================

    private Node node(Kind kind) {
        return file.child(kind.key());
    }

    public List<String> ids(Kind kind) {
        return List.copyOf(node(kind).get().getKeys(false));
    }

    private void requireExists(Kind kind, String id) {
        // 점이 든 이름은 다른 트리거의 안쪽을 가리킨다
        if (!ids(kind).contains(id) || !node(kind).get().isConfigurationSection(id)) throw new IllegalArgumentException("없는 " + kind.label() + " 트리거입니다: " + id);
    }

    /**
     * 할 일을 하나 더한다. 없는 트리거면 새로 만들고, 바라보는 블록이나 완드로 고른 구역을 붙인다.
     *
     * @param type 할 일의 종류
     * @param key  내용을 적을 항목
     */
    public void addAction(Player player, Kind kind, String id, String type, String key, String text) {
        boolean isNew = !ids(kind).contains(id);
        if (isNew && !Triggers.NAME.matcher(id).matches()) throw new IllegalArgumentException("이름에는 글자, 숫자, -, _만 쓸 수 있습니다: " + id);
        requirePermission(player, actions.permission(type));
        edit(player, kind, id, section -> {
            if (isNew) place(player, kind, section);
            List<Object> all = Sections.list(section, ACTIONS);
            Map<String, Object> action = new LinkedHashMap<>();
            action.put("type", type);
            action.put(key, text);
            all.add(action);
            section.set(ACTIONS, all);
        });
        player.sendMessage("§a[트리거] §f" + title(kind, id) + "§a" + (isNew ? "을(를) 만들었습니다." : "에 할 일을 더했습니다.") + " §7고치려면 /트리거 수정 " + kind.label() + " " + id);
    }

    /** 블록을 더하거나 구역을 다시 정한다. */
    public void move(Player player, Kind kind, String id) {
        requireExists(kind, id);
        edit(player, kind, id, section -> place(player, kind, section));
        player.sendMessage("§a[트리거] §f" + title(kind, id) + (kind == Kind.CLICK ? "§a에 블록을 더했습니다." : "§a의 구역을 다시 정했습니다."));
    }

    private void place(Player player, Kind kind, ConfigurationSection section) {
        switch (kind) {
            case COMMAND -> {
            }
            case CLICK -> {
                BlockSpot spot = BlockListMenu.lookedAt(player);
                List<Object> all = Sections.list(section, BlockListMenu.PATH);
                if (all.contains(spot.toMap())) throw new IllegalArgumentException("이미 넣은 블록입니다: " + spot);
                all.add(spot.toMap());
                section.set(BlockListMenu.PATH, all);
            }
            case AREA -> {
                Area area = wand.selection(player);
                section.set(AREA, null);
                area.toMap().forEach((key, value) -> section.set(AREA + "." + key, value));
                player.sendMessage("§7구역: " + area);
            }
        }
    }

    private void edit(Player player, Kind kind, String id, Consumer<ConfigurationSection> change) {
        node(kind).change(group -> {
            ConfigurationSection section = Sections.copy(group.getConfigurationSection(id));
            requirePermission(player, actions.permission(section)); // 콘솔 명령어가 든 트리거
            change.accept(section);
            Sections.replace(group, id, section);
        });
    }

    private static void requirePermission(Player player, String permission) {
        if (permission != null && !player.hasPermission(permission)) throw new IllegalArgumentException("콘솔 명령어를 다룰 권한이 없습니다: " + permission);
    }

    private static String title(Kind kind, String id) {
        return kind == Kind.COMMAND ? "/" + id : kind.label() + " 트리거 " + id;
    }
}
