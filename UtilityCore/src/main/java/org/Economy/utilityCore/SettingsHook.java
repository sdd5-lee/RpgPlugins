package org.Economy.utilityCore;

import org.Economy.utilityCore.itembook.manager.ItemBookManager;
import org.Economy.utilityCore.itembook.manager.ItemBookSettingsManager;
import org.Economy.utilityCore.itembook.manager.RewardTableManager;
import org.Economy.utilityCore.manager.RandomBoxManager;
import org.Economy.utilityCore.nbtenchant.manager.EnchantValue;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.NamedListMenu;
import org.rpg.rpgCore.settings.SettingsPage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/** /서버설정의 랜덤상자, 인챈트, 부활 창. RpgCore가 있을 때만 불러온다. */
final class SettingsHook {

    private static final String PERMISSION = "utilitycore.admin";

    private final UtilityCore plugin;
    private final RandomBoxManager boxes;
    private final RewardTableManager tables;
    private final ItemBookManager books;
    private final ItemBookSettingsManager bookSettings;
    private final RpgCoreApi core;
    private final Editing editing;

    SettingsHook(UtilityCore plugin, RandomBoxManager boxes, RewardTableManager tables, ItemBookManager books, ItemBookSettingsManager bookSettings) {
        this.plugin = plugin;
        this.boxes = boxes;
        this.tables = tables;
        this.books = books;
        this.bookSettings = bookSettings;
        this.core = plugin.getServer().getServicesManager().load(RpgCoreApi.class);
        this.editing = new Editing(plugin, core, PERMISSION);
    }

    void register(UtilitySettings settings) {
        ConfigFile file = core.openConfig(plugin.getDataFolder().toPath().resolve("config.yml"), settings::read);
        settings.setWriter(file::change);
        ItemGiver.setMailbox(core::giveItems);
        core.registerSettings(SettingsPage.of(plugin, core, "랜덤상자, 인챈트, 부활", Material.CHEST, PERMISSION, file, List.of(
                list("랜덤상자", new BoxSource()),
                list("보상테이블", new TableSource()),
                list("도감", new BookSource()),
                Fields.group("인챈트 수치", Material.ENCHANTED_BOOK, enchantFields(), "바꾸면 장비의 설명도 바뀝니다."),
                Fields.toggle(UtilitySettings.RESPAWN_ENABLED, "정한 장소에서 부활", true, "끄면 침대나 월드 스폰에서 부활합니다."),
                Fields.place(UtilitySettings.RESPAWN, "부활 장소"),
                Fields.place(UtilitySettings.RETURN, "귀환권의 도착 장소"),
                Fields.integer(UtilitySettings.RETURN_SECONDS, "귀환권의 시전 시간(초)", UtilitySettings.DEFAULT_RETURN_SECONDS, 0, UtilitySettings.MAX_RETURN_SECONDS,
                        "그동안 다치면 취소됩니다. 0이면 바로 이동합니다."),
                Fields.toggle(UtilitySettings.SCANNER_ENABLED, "광물 탐지기", false, "끄면 가지고 있는 탐지기도 쓸 수 없습니다.")),
                "랜덤상자, 보상테이블, 도감", "인챈트 수치, 부활과 귀환"));
    }

    private Field list(String name, NamedListMenu.Source source) {
        return Fields.button(source.icon(), name, now -> List.of("§f" + source.names().size() + "개"),
                (menu, player) -> new NamedListMenu(editing, "§8" + name, source, menu.returnTo(player)).open(player));
    }

    private static List<Field> enchantFields() {
        List<Field> fields = new ArrayList<>();
        for (EnchantValue value : EnchantValue.values()) {
            fields.add(Fields.decimal(value.path(), value.enchant() + " " + value.label(), value.fallback(), value.step(), 0, value.max()));
        }
        return fields;
    }

    private static void requireNew(boolean made, String name) {
        if (!made) throw new IllegalArgumentException("이미 있는 이름입니다: " + name);
    }

    private final class BoxSource implements NamedListMenu.Source {
        @Override
        public String noun() {
            return "랜덤상자";
        }

        @Override
        public Material icon() {
            return Material.CHEST;
        }

        @Override
        public Collection<String> names() {
            return new TreeSet<>(boxes.getBoxNames());
        }

        @Override
        public List<String> describe(String name) {
            return List.of("§7구성품 " + boxes.getItems(name).size() + "개");
        }

        @Override
        public void create(String name) {
            requireNew(boxes.createBox(name), name);
        }

        @Override
        public void delete(String name) {
            boxes.deleteBox(name);
        }

        @Override
        public List<String> deleteWarning() {
            return List.of("§7이미 나눠 준 상자와", "§7뽑기 블록은 열리지 않게 됩니다.");
        }

        @Override
        public void edit(Player player, String name, Runnable back) {
            new RandomBoxMenu(editing, boxes, name, back).open(player);
        }
    }

    private final class TableSource implements NamedListMenu.Source {
        @Override
        public String noun() {
            return "보상테이블";
        }

        @Override
        public Material icon() {
            return Material.BARREL;
        }

        @Override
        public Collection<String> names() {
            return tables.getTableList();
        }

        @Override
        public List<String> describe(String name) {
            return List.of("§7아이템 " + tables.countItems(name) + "개");
        }

        @Override
        public void create(String name) {
            requireNew(tables.createTable(name), name);
        }

        @Override
        public void delete(String name) {
            tables.deleteTable(name);
        }

        @Override
        public List<String> deleteWarning() {
            return List.of("§7이 보상을 쓰는 도감에서는", "§7아무것도 나오지 않게 됩니다.");
        }

        @Override
        public void edit(Player player, String name, Runnable back) {
            tables.openEditGUI(player, name);
        }
    }

    private final class BookSource implements NamedListMenu.Source {
        @Override
        public String noun() {
            return "도감";
        }

        @Override
        public Material icon() {
            return Material.BOOK;
        }

        @Override
        public Collection<String> names() {
            return books.getBookList();
        }

        @Override
        public List<String> describe(String name) {
            return List.of("§7등록할 아이템 " + books.getItemIds(name).size() + "개");
        }

        @Override
        public void create(String name) {
            requireNew(books.createBook(name), name);
        }

        @Override
        public void delete(String name) {
            books.deleteBook(name);
        }

        @Override
        public List<String> deleteWarning() {
            return List.of("§7등록할 아이템과 보상 설정이 모두 사라집니다.");
        }

        @Override
        public void edit(Player player, String name, Runnable back) {
            bookSettings.openMainHub(player, name);
        }

        @Override
        public String extra() {
            return "도감 책 받기";
        }

        @Override
        public void onExtra(Player player, String name, Runnable back) {
            ItemGiver.give(player, books.createBookItem(name), "도감");
        }
    }
}
