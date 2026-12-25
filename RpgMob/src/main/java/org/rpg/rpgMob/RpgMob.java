package org.rpg.rpgMob;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.teamPlugin.api.PartyApi;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgMob.api.RpgMobApi;
import org.rpg.rpgMob.command.ExpCommand;
import org.rpg.rpgMob.command.GroundAdminCommand;
import org.rpg.rpgMob.command.MobAdminCommand;
import org.rpg.rpgMob.content.DefinitionStore;
import org.rpg.rpgMob.content.Drop;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.content.MobFiles;
import org.rpg.rpgMob.content.Settings;
import org.rpg.rpgMob.effect.Effects;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.ground.Grounds;
import org.rpg.rpgMob.ground.IdleTracker;
import org.rpg.rpgMob.ground.Spot;
import org.rpg.rpgMob.gui.MobMenus;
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
import org.rpg.rpgMob.mob.SpotSpawner;
import org.rpg.rpgMob.mythic.MobPack;
import org.rpg.rpgMob.mythic.MythicEngine;
import org.rpg.rpgMob.reward.ExpService;
import org.rpg.rpgMob.reward.KillRewards;
import org.rpg.rpgMob.reward.LootRoller;
import org.rpg.rpgMob.skill.MobActions;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.stream.Stream;

/** MythicMobs 몬스터에 RPG 스탯, 주인, 경험치, 전리품을 붙인다. */
public final class RpgMob extends JavaPlugin {

    /** 기본 몬스터 파일. mobs 폴더와 mythic 폴더에 같은 이름으로 들어 있다. */
    private static final List<String> BUNDLED = List.of("midgard", "boss");
    /** 보스 패턴의 이펙트. mythic 폴더에만 있다. */
    private static final String EFFECTS = "boss.skill.yml";
    private static final int SECOND = 20;

    private MobFiles files;
    private RpgStatApi stats;
    private Grounds grounds;
    private MobStats mobStats;
    private MobSpawns spawns;
    private Effects effects;
    private SpotSpawner spots;
    private ExpService exp;
    private ItemNames items;
    private MobMenus menus;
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
        files = new MobFiles(this, core, this::applyChanges);
        IdleTracker idle = new IdleTracker(() -> settings().idleSeconds(), System::nanoTime);
        grounds = new Grounds(files.grounds(), this::settings, idle);
        try {
            files.install(BUNDLED);
            files.load();
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "설정 파일을 읽지 못해 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        items = new ItemNames(core);
        exp = new ExpService(core, stats, files::table);
        mobStats = new MobStats(mobs(), this::settings);
        spawns = new MobSpawns(this, stats, mobs(), grounds, this::settings);
        effects = new Effects(this);
        spots = new SpotSpawner(grounds, idle, spawns);
        Owners owners = new Owners(() -> settings().ownerSeconds(), System::nanoTime);
        KillRewards rewards = new KillRewards(core, stats, this::settings, grounds, idle, owners, exp,
                new LootRoller(items, this::settings, getLogger()), connectParty(), connectMoney());
        stats.registerMobProvider(mobStats);
        connectMythic();

        core.registerReward(EntryType.of("exp", "경험치", Material.EXPERIENCE_BOTTLE, Fields.integer("amount", "경험치", 100, 1, Integer.MAX_VALUE)), entry -> {
            long amount = entry.integer("amount", 1);
            return (Reward) (player, context) -> {
                exp.add(player, amount);
                player.sendMessage("§a[보상] §f경험치 " + amount + "을(를) 받았습니다.");
            };
        });
        getServer().getServicesManager().register(RpgMobApi.class, new MobApi(mobs(), spawns, exp, grounds, idle, effects), this, ServicePriority.Normal);
        players = new PlayerListener(stats, this::settings, grounds, idle, exp);
        getServer().getPluginManager().registerEvents(players, this);
        getServer().getPluginManager().registerEvents(new MobListener(this, mobs(), spawns, owners, rewards), this);
        menus = new MobMenus(this, core, stats, files);
        core.registerSettings(menus.page());
        register("경험치", new ExpCommand(stats, exp));
        register("몬스터관리", new MobAdminCommand(this));
        register("사냥터관리", new GroundAdminCommand(this));

        Bukkit.getScheduler().runTaskTimer(this, players, SECOND, SECOND);
        Bukkit.getScheduler().runTaskTimer(this, spots, SECOND, SECOND);
        Bukkit.getScheduler().runTask(this, () -> {
            for (World world : Bukkit.getWorlds()) world.getLivingEntities().forEach(spawns::loaded);
            getLogger().info("몬스터 " + mobs().all().size() + "종, 사냥터 " + grounds.store().all().size() + "곳을 불러왔습니다.");
        });
        // RpgSkill도 켜질 때 MythicMobs를 다시 읽게 할 수 있으므로 그보다 늦게 확인한다
        if (mythic != null) Bukkit.getScheduler().runTaskLater(this, this::checkMythic, 5 * SECOND);
    }

    @Override
    public void onDisable() {
        if (players != null) {
            spots.clear();
            if (settings().expBar()) players.restoreBars();
            stats.unregisterMobProvider(mobStats);
            effects.clear();
        }
    }

    // ==========================================
    // 명령어와 창이 쓰는 것
    // ==========================================

    public Settings settings() {
        return files.settings();
    }

    public DefinitionStore<MobDef> mobs() {
        return files.mobs();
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

    public SpotSpawner spots() {
        return spots;
    }

    public ExpService exp() {
        return exp;
    }

    public ItemNames items() {
        return items;
    }

    public MobMenus menus() {
        return menus;
    }

    public MobFiles files() {
        return files;
    }

    /** 파일을 모두 다시 읽고, 관리자에게 보여 줄 결과를 돌려준다. */
    public String reload() {
        List<String> problems = files.reload();
        StringBuilder result = new StringBuilder("몬스터 " + mobs().all().size() + "종, 사냥터 " + files.grounds().all().size()
                + "곳을 다시 읽었습니다. MythicMobs 파일을 고쳤으면 /mm reload도 해 주세요.");
        if (!problems.isEmpty()) result.append("\n§e잘못된 곳이 ").append(problems.size()).append("개 있습니다.");
        for (String problem : problems) result.append("\n§7- ").append(problem);
        return result.toString();
    }

    /** 숫자가 바뀐 뒤 살아 있는 몬스터와 경험치 바에 적용한다. */
    private void applyChanges() {
        if (players == null) return; // 아직 켜지는 중
        if (!settings().expBar()) players.restoreBars();
        spawns.refreshAll();
    }

    /** 사냥하는 데 빠진 것. */
    public List<String> findProblems() {
        List<String> problems = new ArrayList<>();
        if (mythic == null) problems.add("MythicMobs가 없어서 몬스터가 나오지 않습니다.");
        for (MobDef def : mobs().all()) {
            if (mythic != null && !mythic.exists(def.id())) problems.add("MythicMobs에 없는 몬스터: " + def.id());
            findMissingItems(def.id(), def.drops(), problems);
        }
        for (Ground ground : grounds.store().all()) {
            if (ground.area() == null) problems.add(ground.name() + "의 구역이 없습니다: /사냥터관리 구역 " + ground.id() + " 1");
            else if (ground.spots().isEmpty()) problems.add(ground.name() + "에 몬스터가 나오는 자리가 없습니다: /사냥터관리 자리추가 " + ground.id());
            for (Spot spot : ground.spots()) findSpotProblem(ground, spot, problems);
            findMissingItems(ground.id(), ground.drops(), problems);
        }
        int old = spawns.engine().oldSpawners();
        if (old > 0) problems.add("예전 방식의 스포너가 " + old + "개 남아 있습니다. 자리를 정했으면 지워 주세요: /사냥터관리 스포너정리");
        return problems;
    }

    private void findSpotProblem(Ground ground, Spot spot, List<String> problems) {
        String where = ground.name() + "의 " + spot.id() + " 자리";
        Location center = spot.center();
        if (center == null) problems.add(where + (spot.at() == null ? "를 정하지 않았습니다: /사냥터관리 자리이동 " + ground.id() + " " + spot.id() : "의 월드가 없습니다: " + spot.at().world()));
        else if (ground.area() != null && !ground.contains(center)) problems.add(where + "가 구역 밖에 있어서 공통 드롭이 나오지 않습니다.");
        if (spot.mobs().isEmpty()) problems.add(where + "에 나올 몬스터가 없습니다.");
        for (String mob : spot.mobs().keySet()) if (mobs().get(mob) == null) problems.add(where + "에 등록하지 않은 몬스터: " + mob);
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
            packInstalled = MobPack.install(this, plugin.getDataFolder().toPath(), Stream.concat(BUNDLED.stream().map(name -> name + ".mob.yml"), Stream.of(EFFECTS)).toList());
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "기본 몬스터를 MythicMobs 폴더에 넣지 못했습니다.", e);
        }
        mythic = new MythicEngine(this, spawns, new MobActions(this, stats), effects);
        spawns.setEngine(mythic);
        getServer().getPluginManager().registerEvents(mythic, this);
    }

    /** MythicMobs는 우리보다 먼저 켜지면서 파일을 읽는다. 방금 넣은 파일이나 우리 부품을 모르면 한 번 다시 읽게 한다. */
    private void checkMythic() {
        boolean missing = mythic.skills().stream().noneMatch(name -> name.startsWith(RpgMobApi.BOSS_EFFECT)) || mobs().ids().stream().anyMatch(id -> !mythic.exists(id));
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
