package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.api.PartyApi;
import org.farmPlugin.teamPlugin.command.PartyChatCommand;
import org.farmPlugin.teamPlugin.command.PartyCommand;
import org.farmPlugin.teamPlugin.finder.FinderMenus;
import org.farmPlugin.teamPlugin.party.PartyService;
import org.farmPlugin.teamPlugin.party.PartySettings;
import org.farmPlugin.teamPlugin.party.PartyStore;
import org.farmPlugin.teamPlugin.sidebar.PartySidebar;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SectionType;
import org.rpg.rpgCore.settings.SettingsPage;

import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;

/** 파티 플러그인. 다른 모듈은 ServicesManager의 PartyApi로 쓴다. */
public final class TeamPlugin extends JavaPlugin {

    private static final long SECOND_TICKS = 20;
    private static final long SAVE_TICKS = 5 * SECOND_TICKS;
    private static final long SIDEBAR_TICKS = SECOND_TICKS / 2;

    private PartyService service;
    private PartyStore store;
    private PartySidebar sidebar;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new PartyStore(getDataFolder().toPath().resolve("parties.yml"), getLogger());
        service = new PartyService(new ConfigReader(getConfig(), ignored -> { }).settings(), System::currentTimeMillis,
                new PartyAnnouncer(() -> service.settings().maxSize()));
        sidebar = new PartySidebar(service);
        RpgCoreApi core = getServer().getServicesManager().load(RpgCoreApi.class);
        ConfigFile config = core.openConfig(getDataFolder().toPath().resolve("config.yml"), this::readConfig);
        config.load(getLogger());
        try {
            service.restore(store.load());
        } catch (IOException e) {
            // 깨진 파일을 옮기지도 못했다. 계속하면 원본을 덮어쓰므로 켜지 않는다.
            getLogger().log(Level.SEVERE, "파티 파일을 읽지도 옮기지도 못해 플러그인을 끕니다.", e);
            service = null;
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) service.connected(player.getUniqueId(), player.getName());

        PartyActions actions = new PartyActions(service);
        FinderMenus finder = new FinderMenus(this, service, actions);
        getServer().getPluginManager().registerEvents(new ConnectionListener(service, sidebar), this);
        register("파티", new PartyCommand(service, actions, finder, player -> core.openSettings(player, getName())));
        register("파티채팅", new PartyChatCommand(service));
        core.registerSettings(SettingsPage.of(this, core, "파티", Material.PLAYER_HEAD, "teamplugin.admin", config, settingFields(),
                "최대 인원, 자리를 남기는 시간, 모집 목적"));
        getServer().getServicesManager().register(PartyApi.class, new PartyApiImpl(service), this, ServicePriority.Normal);

        Bukkit.getScheduler().runTaskTimer(this, service::tick, SECOND_TICKS, SECOND_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, this::saveIfChanged, SAVE_TICKS, SAVE_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, sidebar::update, SIDEBAR_TICKS, SIDEBAR_TICKS);

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            TeamExpansion expansion = new TeamExpansion(service, getDescription().getVersion());
            expansion.register();
            Bukkit.getScheduler().runTaskTimer(this, expansion::refresh, 1, SECOND_TICKS);
        }
    }

    @Override
    public void onDisable() {
        if (sidebar != null) sidebar.clear();
        if (service != null) saveIfChanged();
        if (store != null) store.close();
    }

    private Runnable readConfig(ConfigurationSection yaml, Consumer<String> problems) {
        ConfigReader reader = new ConfigReader(yaml, problems);
        PartySettings settings = reader.settings();
        List<FinderTarget> targets = reader.targets(settings.maxSize());
        boolean showSidebar = reader.sidebarEnabled();
        return () -> {
            service.configure(settings, targets);
            sidebar.setEnabled(showSidebar);
        };
    }

    private static List<Field> settingFields() {
        SectionType target = new SectionType("모집 목적", (id, now) -> {
            Material icon = Material.matchMaterial(now.getString("icon", ""));
            return Menu.button(icon == null ? Material.BARRIER : icon, "§b" + now.getString("name", id),
                    List.of("§7가장 적은 인원: §f" + now.getInt("min-size", ConfigReader.MIN_SIZE) + "명"));
        }, List.of(
                Fields.text("name", "이름", null),
                Fields.material("icon", "그림", Material.IRON_SWORD),
                Fields.integer("min-size", "가장 적은 인원", ConfigReader.MIN_SIZE, ConfigReader.MIN_SIZE, ConfigReader.SIDEBAR_LINES)), draft -> {
            draft.set("name", "새 목적");
            draft.set("icon", Material.IRON_SWORD.name());
            draft.set("min-size", ConfigReader.MIN_SIZE);
        }, "§7이 목적으로 올린 모집은 내려갑니다.");
        return List.of(
                Fields.integer("party.max-size", "최대 인원", 8, ConfigReader.MIN_SIZE, ConfigReader.SIDEBAR_LINES, "줄여도 이미 모인 파티는 그대로입니다."),
                Fields.entries("finder.targets", "모집 목적", Material.OAK_SIGN, target, "파티 찾기에서 고르는 목적입니다."),
                Fields.integer("finder.note-length", "한마디의 최대 글자 수", 30, 0, ConfigReader.MAX_NOTE),
                Fields.integer("party.seat-seconds", "끊긴 자리를 남기는 시간(초)", 300, 1, ConfigReader.MAX_SECONDS),
                Fields.integer("party.leader-transfer-seconds", "파티장을 넘기는 시간(초)", 60, 1, ConfigReader.MAX_SECONDS, "파티장이 이만큼 접속하지 않으면", "다음 사람이 파티장이 됩니다."),
                Fields.integer("party.request-seconds", "초대와 신청이 유효한 시간(초)", 60, 1, ConfigReader.MAX_SECONDS),
                Fields.toggle("sidebar.enabled", "오른쪽 점수판", true));
    }

    private void saveIfChanged() {
        if (service.takeDirty()) store.save(service.snapshot());
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
