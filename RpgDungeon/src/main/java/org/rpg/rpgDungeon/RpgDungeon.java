package org.rpg.rpgDungeon;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.event.Listener;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.api.PartyApi;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.FileSaver;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgDungeon.command.DungeonAdminCommand;
import org.rpg.rpgDungeon.command.DungeonCommand;
import org.rpg.rpgDungeon.content.Content;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.edit.Editor;
import org.rpg.rpgDungeon.listener.BattleListener;
import org.rpg.rpgDungeon.listener.GateListener;
import org.rpg.rpgDungeon.listener.RunListener;
import org.rpg.rpgDungeon.listener.SkillListener;
import org.rpg.rpgDungeon.listener.WorldListener;
import org.rpg.rpgDungeon.reward.DailyCounts;
import org.rpg.rpgDungeon.reward.RewardService;
import org.rpg.rpgDungeon.room.Rooms;
import org.rpg.rpgDungeon.run.Arenas;
import org.rpg.rpgDungeon.run.Entrance;
import org.rpg.rpgDungeon.run.FieldBosses;
import org.rpg.rpgDungeon.run.Passage;
import org.rpg.rpgDungeon.run.Runs;
import org.rpg.rpgDungeon.run.Services;
import org.rpg.rpgDungeon.wand.BossWand;
import org.rpg.rpgDungeon.wand.WandListener;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgMob.api.RpgMobApi;
import org.rpg.rpgQuest.api.RpgQuestApi;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;

/** 보스전, 파티마다 따로 열리는 던전, 불씨 퍼즐, 초월 시험, 보스를 소환하는 완드. */
public final class RpgDungeon extends JavaPlugin {

    private static final List<String> FILES = List.of("config.yml", "dungeons.yml", "rooms.yml");
    private static final String BOSSES = "bosses";
    private static final List<String> BOSS_FILES = List.of("midgard.yml", "trial.yml");

    private RpgCoreApi core;
    private FileSaver saver;
    private Content content;
    private Services services;
    private DailyCounts daily;
    private Rooms rooms;
    private Runs runs;
    private Entrance entrance;
    private FieldBosses fields;
    private Arenas arenas;
    private BossWand wand;
    private Editor editor;

    @Override
    public void onEnable() {
        ServicesManager found = getServer().getServicesManager();
        core = found.load(RpgCoreApi.class);
        RpgStatApi stats = found.load(RpgStatApi.class);
        RpgItemApi items = found.load(RpgItemApi.class);
        RpgMobApi mobs = found.load(RpgMobApi.class);
        RpgQuestApi quests = found.load(RpgQuestApi.class);
        PartyApi parties = found.load(PartyApi.class);
        if (core == null || stats == null || items == null || mobs == null || quests == null || parties == null) {
            getLogger().severe("RpgStat, RpgCore, RpgItem, RpgMob, RpgQuest, TeamPlugin 중에 켜지지 않은 것이 있어 플러그인을 끕니다.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        saver = new FileSaver(getLogger(), "RpgDungeon-저장");
        content = new Content(core, stats, saver, getDataFolder().toPath(), getLogger());
        try {
            installFiles();
            content.read();
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "설정 파일을 읽지 못해 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        services = new Services(this, core, stats, items, mobs, quests, parties, content);
        daily = new DailyCounts(core, content);
        editor = new Editor(this);
        core.registerSettings(new SettingsPage(getName(), "던전과 보스", Material.DRAGON_HEAD, Editor.PERMISSION,
                List.of("던전, 보스의 공격과 기믹, 방, 보상"), editor::openHub));

        // 조건과 보상은 다른 모듈이 모두 등록한 뒤에 읽는다
        Bukkit.getScheduler().runTask(this, this::start);
    }

    private void start() {
        content.parse();
        getLogger().info("던전 " + content.dungeons().all().size() + "개, 보스 " + content.bosses().all().size() + "명을 불러왔습니다.");
        try {
            rooms = new Rooms(this, content.settings().world());
        } catch (IllegalStateException e) {
            getLogger().severe(e.getMessage() + " config.yml의 world에 쓰지 않는 이름을 적고 서버를 다시 켜세요.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Passage passage = new Passage(core, services.stats());
        runs = new Runs(services, new RewardService(services, daily), rooms, passage);
        entrance = new Entrance(services, runs, rooms);
        fields = new FieldBosses(services);
        wand = new BossWand(this);
        arenas = new Arenas(runs, fields);
        addFinderTargets();
        register("던전", new DungeonCommand(this));
        register("던전관리", new DungeonAdminCommand(this));
        listen(new BattleListener(arenas));
        listen(new RunListener(this, arenas));
        listen(new WorldListener(rooms.world()));
        listen(new GateListener(services));
        listen(new WandListener(this, wand));
        // 다른 플러그인의 클래스를 쓰므로 있을 때만 불러온다
        if (getServer().getPluginManager().isPluginEnabled("RpgSkill")) listen(new SkillListener(arenas));
        Bukkit.getOnlinePlayers().forEach(runs::joined);
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 1, 1);
    }

    private void tick() {
        rooms.tick();
        entrance.tick();
        runs.tick();
        fields.tick();
    }

    private void listen(Listener listener) {
        getServer().getPluginManager().registerEvents(listener, this);
    }

    @Override
    public void onDisable() {
        if (runs != null) {
            entrance.cancelAll();
            runs.closeAll();
            fields.closeAll();
            rooms.close();
        }
        if (saver != null) saver.close();
    }

    // ==========================================
    // 설정 파일
    // ==========================================

    private void installFiles() throws IOException {
        for (String name : FILES) if (!Files.exists(path(name))) saveResource(name, false);
        // 폴더가 없을 때만 넣는다. 관리자가 지운 파일이 다시 생기지 않는다
        if (Files.isDirectory(path(BOSSES))) return;
        for (String name : BOSS_FILES) saveResource(BOSSES + "/" + name, false);
    }

    private Path path(String name) {
        return getDataFolder().toPath().resolve(name);
    }

    /** 열려 있는 던전은 전에 읽은 설정으로 끝까지 한다. 결과를 한 줄로 돌려준다. */
    public String reload() {
        try {
            content.read();
            content.parse();
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "설정 파일을 다시 읽지 못했습니다.", e);
            return "§c읽지 못한 파일이 있습니다: " + e.getMessage();
        }
        addFinderTargets();
        return "던전 " + content.dungeons().all().size() + "개, 보스 " + content.bosses().all().size() + "명, 방 " + content.rooms().all().size() + "개를 다시 읽었습니다.";
    }

    /** 파티 찾기에서 보스를 골라 모을 수 있게 한다. 혼자 들어갈 수 있어도 모집은 두 명부터다. */
    private void addFinderTargets() {
        for (Dungeon dungeon : content.dungeons().all()) {
            if (dungeon.kind() != Dungeon.Kind.BOSS || dungeon.maxPlayers() < 2) continue;
            services.parties().addFinderTarget(new FinderTarget(dungeon.id(), dungeon.name(), dungeon.icon(), Math.max(2, dungeon.minPlayers())));
        }
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    // ==========================================
    // 명령어와 창이 쓰는 것
    // ==========================================

    public RpgCoreApi core() {
        return core;
    }

    public Content content() {
        return content;
    }

    public Services services() {
        return services;
    }

    public DailyCounts daily() {
        return daily;
    }

    public Rooms rooms() {
        return rooms;
    }

    public Runs runs() {
        return runs;
    }

    public Entrance entrance() {
        return entrance;
    }

    public FieldBosses fields() {
        return fields;
    }

    public Arenas arenas() {
        return arenas;
    }

    public BossWand wand() {
        return wand;
    }

    public Editor editor() {
        return editor;
    }
}
