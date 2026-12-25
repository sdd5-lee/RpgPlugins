package org.Economy.economyShop;

import org.Economy.economyShop.shop.ShopManager;
import org.Economy.economyShop.shop.ShopSettingsManager;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.NamedListMenu;
import org.rpg.rpgCore.settings.Node;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgCore.settings.SettingsPage;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** /서버설정의 상점 창. RpgCore가 있을 때만 불러온다. */
final class SettingsHook implements NamedListMenu.Source {

    private static final String PERMISSION = "economyshop.admin";
    private static final int DEFAULT_SIZE = 54;
    private static final String DEFAULT_FRAME = "line";

    private final ShopManager shops;
    private final ShopSettingsManager items;
    private final Editing editing;

    private SettingsHook(ShopManager shops, ShopSettingsManager items, Editing editing) {
        this.shops = shops;
        this.items = items;
        this.editing = editing;
    }

    /** @return 상점 목록 창을 여는 일 */
    static Consumer<Player> register(Plugin plugin, ShopManager shops, ShopSettingsManager items) {
        RpgCoreApi core = plugin.getServer().getServicesManager().load(RpgCoreApi.class);
        Editing editing = new Editing(plugin, core, PERMISSION);
        SettingsHook source = new SettingsHook(shops, items, editing);
        core.registerSettings(new SettingsPage(plugin.getName(), "상점", Material.EMERALD, PERMISSION, List.of("상점 만들기, 상품과 가격, 제목, 크기, 틀"),
                (player, back) -> new NamedListMenu(editing, "§8상점", source, back).open(player)));
        return player -> core.openSettings(player, plugin.getName());
    }

    /** 상점 하나의 제목, 크기, 틀. 재고가 거래마다 바뀌므로 파일이 아니라 ShopManager를 거친다. */
    private record Look(ShopManager shops, String shopId) implements Node {
        @Override
        public ConfigurationSection get() {
            return shops.getLook(shopId);
        }

        @Override
        public void change(Consumer<ConfigurationSection> edit) {
            shops.changeLook(shopId, edit);
        }
    }

    private List<Field> fields(String shopId) {
        return List.of(
                Fields.link("상품과 가격", Material.EMERALD, (player, back) -> items.openMainSettingsUI(player, shopId), "상품을 올리고 가격, 재고, 연동을 고칩니다."),
                Fields.link("유저가 보는 창", Material.ENDER_EYE, (player, back) -> shops.openShop(player, shopId), "실제 상점이라서 사고팔면 거래됩니다."),
                Fields.text("title", "제목", null),
                Fields.decimal("size", "칸 수", DEFAULT_SIZE, 9, 9, DEFAULT_SIZE, "한 줄은 9칸입니다."),
                Fields.choice("frame", "틀", DEFAULT_FRAME, () -> Fields.options("none", "없음", "upline", "윗줄", "downline", "아랫줄", "line", "윗줄과 아랫줄", "border", "테두리"),
                        "틀이 놓이는 칸에 상품을 두면", "상품이 보입니다."),
                Fields.material("frameMaterial", "틀의 아이템", Material.GRAY_STAINED_GLASS_PANE));
    }

    @Override
    public String noun() {
        return "상점";
    }

    @Override
    public Material icon() {
        return Material.EMERALD;
    }

    @Override
    public Collection<String> names() {
        return shops.getShopIds();
    }

    @Override
    public List<String> describe(String name) {
        return List.of("§7제목: §f" + shops.getShopTitleById(name), "§7상품 " + shops.getSlotDataMap(name).size() + "개");
    }

    @Override
    public void create(String name) {
        if (!shops.createShop(name, DEFAULT_SIZE, DEFAULT_FRAME, name)) throw new IllegalArgumentException("이미 있는 이름입니다: " + name);
    }

    @Override
    public void delete(String name) {
        shops.deleteShop(name);
    }

    @Override
    public List<String> deleteWarning() {
        return List.of("§7상품과 가격, 재고가 모두 사라집니다.");
    }

    @Override
    public void edit(Player player, String name, Runnable back) {
        new SettingsMenu(editing, "§8상점: " + name, new Look(shops, name), fields(name), back).open(player);
    }

    @Override
    public String extra() {
        return "복사";
    }

    @Override
    public void onExtra(Player player, String name, Runnable back) {
        NamedListMenu.ask(editing, player, name + "을(를) 복사해 만들 상점의 이름을 입력하세요.", copy -> {
            if (!shops.copyShop(name, copy, shops.getShopTitleById(name))) throw new IllegalArgumentException("이미 있는 이름이거나 원본 상점이 없습니다.");
        }, copy -> edit(player, copy, back), back);
    }
}
