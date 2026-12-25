package org.rpg.rpgItem;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.MenuListener;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgItem.command.CraftAdminCommand;
import org.rpg.rpgItem.command.ItemAdminCommand;
import org.rpg.rpgItem.command.MenuCommand;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.ContentLoader;
import org.rpg.rpgItem.craft.CraftService;
import org.rpg.rpgItem.craft.CustomMaterials;
import org.rpg.rpgItem.craft.DismantleService;
import org.rpg.rpgItem.craft.FileSaver;
import org.rpg.rpgItem.craft.RecipeBook;
import org.rpg.rpgItem.craft.RuneService;
import org.rpg.rpgItem.edit.EquipmentEditor;
import org.rpg.rpgItem.equip.EffectEngine;
import org.rpg.rpgItem.equip.EquipmentTracker;
import org.rpg.rpgItem.gui.ChatPrompt;
import org.rpg.rpgItem.gui.Menus;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgItem.item.RpgItemSource;
import org.rpg.rpgItem.item.VanillaGuard;
import org.rpg.rpgItem.link.EconomyMoney;
import org.rpg.rpgItem.link.Enchants;
import org.rpg.rpgItem.link.Money;
import org.rpg.rpgItem.link.UtilityEnchants;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

public final class RpgItem extends JavaPlugin {

    private static final int EQUIPMENT_TICKS = 5;
    private static final List<String> FILES = List.of("config.yml", "options.yml", "effects.yml", "materials.yml", "runes.yml",
            "recipes.yml", "equipment/starter.yml", "equipment/legendary.yml", "equipment/mythic.yml", "equipment/lindwurm.yml");

    private Content content;
    private FileSaver saver;
    private CustomMaterials customMaterials;
    private RecipeBook book;
    private EquipmentEditor editor;
    private EquipmentTracker tracker;

    @Override
    public void onEnable() {
        RpgStatApi stats = service(RpgStatApi.class);
        RpgCoreApi core = service(RpgCoreApi.class);
        Path folder = getDataFolder().toPath();
        saver = new FileSaver(getLogger());
        ItemFactory items = new ItemFactory(this::content);
        customMaterials = new CustomMaterials(folder.resolve("custom-materials.yml"), saver, getLogger());
        book = new RecipeBook(folder.resolve("recipes.yml"), saver, items, getLogger());
        tracker = new EquipmentTracker(stats, items);
        editor = new EquipmentEditor(folder.resolve("custom-equipment.yml"), saver, items, this::content, this::apply);

        // 폴더가 있으면 관리자가 지운 파일을 다시 만들지 않는다. 필요한 파일이 없으면 아래에서 알린다
        boolean first = Files.notExists(folder.resolve("config.yml"));
        if (first) FILES.forEach(file -> saveResource(file, false));
        try {
            reload();
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().log(Level.SEVERE, "설정을 읽지 못해 플러그인을 끕니다. 파일은 고치지 않았습니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        Money money = isEnabled("EconomyCorePlugin") ? new EconomyMoney() : Money.NONE;
        Plugin utilityCore = getServer().getPluginManager().getPlugin("UtilityCore");
        Enchants enchants = utilityCore != null && utilityCore.isEnabled() ? new UtilityEnchants(utilityCore) : null;
        if (enchants == null) getLogger().warning("UtilityCore가 없어서 룬을 쓸 수 없습니다.");

        EffectEngine effects = new EffectEngine(this, stats, tracker, items, this::content);
        ChatPrompt prompt = new ChatPrompt(this);
        Menus menus = new Menus(this, this::content, items, book, new CraftService(book, items, this::content, core, money),
                new DismantleService(book, items, this::content, core, money), new RuneService(items, this::content, core, enchants),
                core, editor, prompt);

        core.registerItems("rpgitem", new RpgItemSource(items));
        getServer().getServicesManager().register(RpgItemApi.class,
                new RpgItemService(this::content, items, tracker, effects, stats), this, ServicePriority.Normal);
        getServer().getPluginManager().registerEvents(tracker, this);
        getServer().getPluginManager().registerEvents(effects, this);
        getServer().getPluginManager().registerEvents(new VanillaGuard(items), this);
        getServer().getPluginManager().registerEvents(prompt, this);

        MenuCommand menuCommand = new MenuCommand(menus);
        register("제작", menuCommand);
        register("분해", menuCommand);
        register("룬", menuCommand);
        register("제작관리", new CraftAdminCommand(this, menus));
        register("장비관리", new ItemAdminCommand(this, menus, customMaterials));

        // 장비가 바뀐 것을 알려 주는 이벤트가 Spigot API에 없어서 짧은 간격으로 비교한다
        Bukkit.getScheduler().runTaskTimer(this, tracker::refreshAll, 1, EQUIPMENT_TICKS);
    }

    @Override
    public void onDisable() {
        if (tracker != null) tracker.shutdown();
        if (saver != null) saver.close();
    }

    /**
     * 설정을 모두 다시 읽는다. 파일이 깨졌으면 예외를 던지고 이전 설정을 계속 쓴다.
     *
     * @return 잘못돼서 뺀 항목의 수
     */
    public int reload() throws IOException, InvalidConfigurationException {
        ContentLoader loader = new ContentLoader(getDataFolder().toPath(), getLogger(), buffNames());
        Content next = loader.load(customMaterials.load(), editor.load());
        book.load(next);
        content = next;
        tracker.forgetAll();
        // 열린 창은 이전 설정의 아이템을 보여 주고 있다
        MenuListener.closeAll(this);
        getLogger().info("아이템 " + next.items().size() + "개, 제작법 " + book.all().size() + "개를 읽었습니다.");
        return loader.problems();
    }

    /** 게임에서 장비 하나를 고쳤을 때, 파일을 다시 읽지 않고 그 장비만 바꾼다. */
    private void apply(Content next, String equipmentId) {
        content = next;
        book.use(next);
        tracker.refreshEquipment(equipmentId);
    }

    /** RpgStat 효과의 이름과 표시 이름. 능력의 설명을 만들고, 없는 효과를 적은 능력을 걸러 낸다. */
    private Map<String, String> buffNames() {
        ConfigurationSection buffs = getServer().getPluginManager().getPlugin("RpgStat").getConfig().getConfigurationSection("buffs");
        Map<String, String> names = new HashMap<>();
        if (buffs != null) buffs.getKeys(false).forEach(id -> names.put(id, buffs.getString(id + ".name", id)));
        return names;
    }

    public Content content() {
        return content;
    }

    private boolean isEnabled(String plugin) {
        return getServer().getPluginManager().isPluginEnabled(plugin);
    }

    private <T> T service(Class<T> type) {
        T service = getServer().getServicesManager().load(type);
        if (service == null) throw new IllegalStateException(type.getSimpleName() + "를 찾지 못했습니다. RpgStat과 RpgCore가 켜져 있는지 확인하세요.");
        return service;
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
