package org.rpg.rpgMob;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.teamPlugin.api.PartyApi;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgMob.api.RpgMobApi;
import org.rpg.rpgMob.command.ExpCommand;
import org.rpg.rpgMob.command.GroundAdminCommand;
import org.rpg.rpgMob.command.MobAdminCommand;
import org.rpg.rpgMob.content.DefinitionStore;
import org.rpg.rpgMob.content.Drop;
import org.rpg.rpgMob.content.ExpTable;
import org.rpg.rpgMob.content.FileSaver;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.content.Settings;
import org.rpg.rpgMob.content.Yaml;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.ground.Grounds;
import org.rpg.rpgMob.ground.IdleTracker;
import org.rpg.rpgMob.link.EconomyMoney;
import org.rpg.rpgMob.link.ItemNames;
import org.rpg.rpgMob.link.Money;
import org.rpg.rpgMob.link.Party;
import org.rpg.rpgMob.link.TeamParty;
import org.rpg.rpgMob.listener.MobListener;
import org.rpg.rpgMob.listener.PlayerListener;
import org.rpg.rpgMob.mob.MobSpawns;
import org.rpg.rpgMob.mob.MobStats;
import org.rpg.rpgMob.mob.Owners;
import org.rpg.rpgMob.mythic.MobPack;
import org.rpg.rpgMob.mythic.MythicEngine;
import org.rpg.rpgMob.reward.ExpService;
import org.rpg.rpgMob.reward.KillRewards;
import org.rpg.rpgMob.reward.LootRoller;
import org.rpg.rpgMob.skill.MobActions;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.stream.Stream;

/** MythicMobs 몬스터에 RPG 스탯, 주인, 경험치, 전리품을 붙인다. */
public final class RpgMob extends JavaPlugin {

    /** 기본 몬스터 파일. mobs 폴더와 mythic 폴더에 같은 이름으로 들어 있다. */
    private static final List<String> BUNDLED = List.of("midgard", "boss");
    /** 게임 안에서 추가한 몬스터를 적는 파일. */
    private static final String ADDED_FILE = "added.yml";
    private static final int SECOND = 20;

    private FileSaver saver;
    private Settings settings;
    private ExpTable table;
    private RpgStatApi stats;
    private DefinitionStore<MobDef> mobs;
    private Grounds grounds;
    private MobStats mobStats;
    private MobSpawns spawns;
    private ExpService exp;
    private ItemNames items;
    private PlayerListener players;
    private MythicEngine mythic;
    /** 이번에 기본 몬스터 파일을 새로 넣었는지. */
    private boolean packInstalled;

    @Override
    public void onEnable() {
        stats = getServer().getServicesManager().load(RpgStatApi.class);
        RpgCoreApi core = getServer().getServicesManager().load(RpgCoreApi.class);
        if (stats == null || core == null) {
            getLogger().severe("RpgStat이나 RpgCore가 켜지지 않아 플러그인을 끕니다.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        saver = new FileSaver(getLogger());
        IdleTracker idle = new IdleTracker(() -> settings.idleSeconds(), System::nanoTime);
        mobs = new DefinitionStore<>(saver, getLogger(), (id, section) -> Yaml.mob(id, section, settings));
        grounds = new Grounds(new DefinitionStore<>(saver, getLogger(), Ground::read), this::settings, idle);
        try {
            installFiles();
            readFiles();
        } catch (IOException | IllegalArgumentException e) {
            getLogger().log(Level.SEVERE, "설정 파일을 읽지 못해 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        items = new ItemNames(core, connectItems());
        exp = new ExpService(core, stats, () -> table);
        mobStats = new MobStats(mobs, this::settings);
        spawns = new MobSpawns(this, stats, mobs, grounds, this::settings);
        Owners owners = new Owners(() -> settings.ownerSeconds(), System::nanoTime);
        KillRewards rewards = new KillRewards(core, stats, this::settings, grounds, idle, owners, exp,
                new LootRoller(items, this::settings, getLogger()), connectParty(), connectMoney());
        stats.registerMobProvider(mobStats);
        connectMythic();

        core.registerReward("exp", entry -> {
            long amount = entry.integer("amount", 1);
            return (Reward) (player, context) -> {
                exp.add(player, amount);
                player.sendMessage("§a[보상] §f경험치 " + amount + "을(를) 받았습니다.");
            };
        });
        getServer().getServicesManager().register(RpgMobApi.class, new MobApi(mobs, spawns, exp, grounds, idle), this, ServicePriority.Normal);
        players = new PlayerListener(stats, this::settings, grounds, idle, exp);
        getServer().getPluginManager().registerEvents(players, this);
        getServer().getPluginManager().registerEvents(new MobListener(this, mobs, spawns, owners, rewards), this);
        register("경험치", new ExpCommand(stats, exp));
        register("몬스터관리", new MobAdminCommand(this));
        register("사냥터관리", new GroundAdminCommand(this));

        Bukkit.getScheduler().runTaskTimer(this, players, SECOND, SECOND);
        Bukkit.getScheduler().runTask(this, () -> {
            for (World world : Bukkit.getWorlds()) world.getLivingEntities().forEach(spawns::loaded);
            getLogger().info("몬스터 " + mobs.all().size() + "종, 사냥터 " + grounds.store().all().size() + "곳을 불러왔습니다.");
        });
        // RpgSkill도 켜질 때 MythicMobs를 다시 읽게 할 수 있으므로 그보다 늦게 확인한다
        if (mythic != null) Bukkit.getScheduler().runTaskLater(this, this::checkMythic, 5 * SECOND);
    }

    @Override
    public void onDisable() {
        if (players != null) {
            if (settings.expBar()) players.restoreBars();
            stats.unregisterMobProvider(mobStats);
        }
        if (saver != null) saver.close();
    }

    // ==========================================
    // 명령어와 창이 쓰는 것
    // ==========================================

    public Settings settings() {
        return settings;
    }

    public DefinitionStore<MobDef> mobs() {
        return mobs;
    }

    public Grounds grounds() {
        return grounds;
    }

    public MobStats stats() {
        return mobStats;
    }

    public MobSpawns spawns() {
        return spawns;
    }

    public ExpService exp() {
        return exp;
    }

    public ItemNames items() {
        return items;
    }

    // ==========================================
    // 설정 파일
    // ==========================================

    private Path file(String name) {
        return getDataFolder().toPath().resolve(name);
    }

    private void installFiles() throws IOException {
        for (String name : List.of("config.yml", "levels.yml", "grounds.yml")) MobPack.copy(this, name, file(name));
        if (Files.isDirectory(file("mobs"))) return; // 지운 파일이 다시 생기지 않게 한다
        for (String name : BUNDLED) MobPack.copy(this, "mobs/" + name + ".yml", file("mobs").resolve(name + ".yml"));
    }

    private void readFiles() throws IOException {
        Settings nextSettings = Settings.read(readYaml("config.yml"));
        ExpTable nextTable = ExpTable.read(readYaml("levels.yml"));
        Settings before = settings;
        settings = nextSettings; // 몬스터를 읽을 때 새 역할을 본다
        try {
            mobs.load(mobFiles());
            grounds.store().load(List.of(file("grounds.yml")));
        } catch (IOException e) {
            settings = before;
            throw e;
        }
        table = nextTable;
    }

    private YamlConfiguration readYaml(String name) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(saver.read(file(name)));
        } catch (InvalidConfigurationException e) {
            throw new IOException("YAML 형식이 잘못되었습니다: " + name, e);
        }
        return yaml;
    }

    private List<Path> mobFiles() throws IOException {
        try (Stream<Path> files = Files.list(file("mobs"))) {
            return files.filter(path -> path.getFileName().toString().endsWith(".yml")).sorted().toList();
        }
    }

    public void addMob(String id, Consumer<ConfigurationSection> fill) {
        if (id.contains(".")) throw new IllegalArgumentException("이름에 .이 들어간 몬스터는 등록할 수 없습니다: " + id);
        mobs.add(id, file("mobs").resolve(ADDED_FILE), fill);
    }

    public void addGround(String id, Consumer<ConfigurationSection> fill) {
        grounds.store().add(id, file("grounds.yml"), fill);
    }

    public String reload() {
        try {
            readFiles();
        } catch (IOException | IllegalArgumentException e) {
            getLogger().log(Level.SEVERE, "설정 파일을 다시 읽지 못했습니다.", e);
            return "§c읽지 못해 그대로 두었습니다: " + e.getMessage();
        }
        spawns.refreshAll();
        return "몬스터 " + mobs.all().size() + "종, 사냥터 " + grounds.store().all().size() + "곳을 다시 읽었습니다. MythicMobs 파일을 고쳤으면 /mm reload도 해 주세요.";
    }

    /** 사냥하는 데 빠진 것. */
    public List<String> findProblems() {
        List<String> problems = new ArrayList<>();
        if (mythic == null) problems.add("MythicMobs가 없어서 몬스터가 나오지 않습니다.");
        for (MobDef def : mobs.all()) {
            if (mythic != null && !mythic.exists(def.id())) problems.add("MythicMobs에 없는 몬스터: " + def.id());
            findMissingItems(def.id(), def.drops(), problems);
        }
        for (Ground ground : grounds.store().all()) {
            if (ground.area() == null) problems.add(ground.name() + "의 구역이 없습니다: /사냥터관리 구역 " + ground.id() + " 1");
            else if (mythic != null && mythic.spawners(ground.id()).isEmpty()) problems.add(ground.name() + "에 스포너가 없습니다: /사냥터관리 스폰 " + ground.id());
            findMissingItems(ground.id(), ground.drops(), problems);
        }
        return problems;
    }

    private void findMissingItems(String where, List<Drop> drops, List<String> problems) {
        for (Drop drop : drops) {
            for (String item : drop.items()) {
                if (!items.exists(item)) problems.add(where + "의 드롭에 없는 아이템: " + item);
            }
        }
    }

    // ==========================================
    // 다른 플러그인
    // ==========================================

    private boolean isEnabled(String plugin) {
        return getServer().getPluginManager().isPluginEnabled(plugin);
    }

    private Function<ItemStack, String> connectItems() {
        RpgItemApi api = isEnabled("RpgItem") ? getServer().getServicesManager().load(RpgItemApi.class) : null;
        return api == null ? item -> null : api::getId;
    }

    private Party connectParty() {
        PartyApi api = isEnabled("TeamPlugin") ? getServer().getServicesManager().load(PartyApi.class) : null;
        return api == null ? Party.NONE : new TeamParty(api);
    }

    private Money connectMoney() {
        return isEnabled("EconomyCorePlugin") ? new EconomyMoney() : Money.NONE;
    }

    private void connectMythic() {
        Plugin plugin = getServer().getPluginManager().getPlugin("MythicMobs");
        if (plugin == null || !plugin.isEnabled()) {
            getLogger().warning("MythicMobs가 없어서 몬스터가 나오지 않습니다. 경험치와 레벨만 동작합니다.");
            return;
        }
        try {
            packInstalled = MobPack.install(this, plugin.getDataFolder().toPath(), BUNDLED.stream().map(name -> name + ".mob.yml").toList());
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "기본 몬스터를 MythicMobs 폴더에 넣지 못했습니다.", e);
        }
        mythic = new MythicEngine(this, spawns, new MobActions(this, stats));
        spawns.setEngine(mythic);
        getServer().getPluginManager().registerEvents(mythic, this);
    }

    /** MythicMobs는 우리보다 먼저 켜지면서 파일을 읽는다. 방금 넣은 파일이나 우리 부품을 모르면 한 번 다시 읽게 한다. */
    private void checkMythic() {
        boolean missing = mobs.ids().stream().anyMatch(id -> !mythic.exists(id));
        if (mythic.registered() > 0 && !(packInstalled && missing)) {
            reportProblems();
            return;
        }
        getLogger().info("몬스터를 등록하려고 MythicMobs의 설정을 한 번 다시 읽습니다.");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mythicmobs reload");
        Bukkit.getScheduler().runTaskLater(this, this::reportProblems, 5 * SECOND);
    }

    private void reportProblems() {
        findProblems().forEach(problem -> getLogger().warning(problem));
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
