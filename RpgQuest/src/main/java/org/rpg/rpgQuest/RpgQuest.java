package org.rpg.rpgQuest;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.FileSaver;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgMob.api.RpgMobApi;
import org.rpg.rpgQuest.api.RpgQuestApi;
import org.rpg.rpgQuest.codex.CodexService;
import org.rpg.rpgQuest.command.CodexCommand;
import org.rpg.rpgQuest.command.QuestAdminCommand;
import org.rpg.rpgQuest.command.QuestCommand;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.edit.Editor;
import org.rpg.rpgQuest.gui.FactionMenu;
import org.rpg.rpgQuest.gui.WarpMenu;
import org.rpg.rpgQuest.link.CoreEntries;
import org.rpg.rpgQuest.link.Mobs;
import org.rpg.rpgQuest.link.RpgMobs;
import org.rpg.rpgQuest.listener.FactionListener;
import org.rpg.rpgQuest.listener.PlayerListener;
import org.rpg.rpgQuest.player.Players;
import org.rpg.rpgQuest.quest.QuestService;
import org.rpg.rpgQuest.story.PortalService;
import org.rpg.rpgQuest.story.StoryService;
import org.rpg.rpgQuest.talk.DialogService;
import org.rpg.rpgQuest.talk.NpcService;
import org.rpg.rpgQuest.talk.TalkService;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;

/** 퀘스트, 대화, 신화 도감, 세계 열기, 불씨와 결말. */
public final class RpgQuest extends JavaPlugin {

    private static final int SECOND = 20;
    private static final int PORTAL_TICKS = 5;
    private static final List<String> FILES = List.of("config.yml", "npcs.yml", "places.yml", "worlds.yml", "portals.yml", "factions.yml", "codex-groups.yml");
    private static final List<String> QUEST_FILES = List.of("midgard.yml", "class.yml");
    private static final List<String> CODEX_FILES = List.of("midgard.yml", "alfheim.yml", "nidavellir.yml", "vanaheim.yml", "niflheim.yml",
            "helheim.yml", "jotunheim.yml", "muspelheim.yml", "asgard.yml");

    private RpgCoreApi core;
    private FileSaver saver;
    private Content content;
    private Players players;
    private QuestService quests;
    private CodexService codex;
    private StoryService story;
    private PortalService portals;
    private DialogService dialogs;
    private TalkService talks;
    private NpcService npcs;
    private Mobs mobs = Mobs.NONE;
    private Editor editor;
    private PlayerListener listener;

    @Override
    public void onEnable() {
        core = getServer().getServicesManager().load(RpgCoreApi.class);
        RpgStatApi stats = getServer().getServicesManager().load(RpgStatApi.class);
        if (core == null || stats == null) {
            getLogger().severe("RpgStat이나 RpgCore가 켜지지 않아 플러그인을 끕니다.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        saver = new FileSaver(getLogger(), "RpgQuest-저장");
        content = new Content(core, saver, getDataFolder().toPath(), getLogger());
        try {
            installFiles();
            content.read();
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "설정 파일을 읽지 못해 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        players = new Players(core);
        quests = new QuestService(core, stats, content, players);
        codex = new CodexService(core, content, players);
        story = new StoryService(core, stats, content, players, quests, codex);
        codex.setOnOpen(story::checkCompletion);
        portals = new PortalService(core, content, story);
        dialogs = new DialogService(content);
        talks = new TalkService(core, content, quests, codex, dialogs, portals, (player, npc) -> new WarpMenu(this, npc).open(player));
        npcs = new NpcService(this, content, players, talks, (player, npc) -> editor.openNpc(player, npc));
        new CoreEntries(content, players, quests, codex, story).register(core, player -> new FactionMenu(this).open(player));
        getServer().getServicesManager().register(RpgQuestApi.class, new QuestApi(content, players, quests, codex, story), this, ServicePriority.Normal);
        // 다른 플러그인의 클래스를 쓰므로 있을 때만 불러온다
        if (getServer().getPluginManager().isPluginEnabled("RpgMob")) {
            RpgMobs link = new RpgMobs(getServer().getServicesManager().load(RpgMobApi.class), players, quests, codex);
            getServer().getPluginManager().registerEvents(link, this);
            mobs = link;
        } else {
            getLogger().warning("RpgMob이 없어서 몬스터 처치를 세지 못하고, 경험치 보상이 든 퀘스트는 잠깁니다.");
        }
        editor = new Editor(this);
        core.registerSettings(new SettingsPage(getName(), "퀘스트, 인물, 도감", Material.WRITABLE_BOOK, Editor.PERMISSION,
                List.of("퀘스트와 대화, 세계와 포털, 신화 도감"), editor::openHub));
        register("퀘스트", new QuestCommand(this));
        register("신화도감", new CodexCommand(this));
        register("퀘스트관리", new QuestAdminCommand(this));

        // 조건과 보상은 다른 모듈이 모두 등록한 뒤에 읽는다
        Bukkit.getScheduler().runTask(this, this::start);
    }

    private void start() {
        content.parse();
        content.moveOldWarps();
        getLogger().info("퀘스트 " + content.quests().all().size() + "개, 도감 항목 " + content.entries().all().size() + "개를 불러왔습니다.");
        listener = new PlayerListener(this);
        getServer().getPluginManager().registerEvents(listener, this);
        getServer().getPluginManager().registerEvents(npcs, this);
        getServer().getPluginManager().registerEvents(new FactionListener(core, players, story, mobs), this);
        Bukkit.getOnlinePlayers().forEach(listener::join);
        Bukkit.getScheduler().runTaskTimer(this, () -> online().forEach(dialogs::tick), 1, 1);
        Bukkit.getScheduler().runTaskTimer(this, () -> online().forEach(portals::tick), PORTAL_TICKS, PORTAL_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, () -> npcs.tick(), 1, SECOND);
        Bukkit.getScheduler().runTaskTimer(this, () -> online().forEach(this::tick), SECOND, SECOND);
    }

    private List<? extends Player> online() {
        return Bukkit.getOnlinePlayers().stream().filter(players::isLoaded).toList();
    }

    private void tick(Player player) {
        story.tick(player);
        quests.tick(player);
        codex.tick(player);
        npcs.tick(player);
    }

    @Override
    public void onDisable() {
        if (listener != null) Bukkit.getOnlinePlayers().forEach(listener::quit);
        if (npcs != null) npcs.removeAll();
        if (saver != null) saver.close();
    }

    // ==========================================
    // 설정 파일
    // ==========================================

    private void installFiles() throws IOException {
        for (String name : FILES) if (!Files.exists(path(name))) saveResource(name, false);
        installFolder("quests", QUEST_FILES);
        installFolder("codex", CODEX_FILES);
    }

    /** 폴더가 없을 때만 넣는다. 관리자가 지운 파일이 다시 생기지 않는다. */
    private void installFolder(String folder, List<String> names) {
        if (Files.isDirectory(path(folder))) return;
        for (String name : names) saveResource(folder + "/" + name, false);
    }

    private Path path(String name) {
        return getDataFolder().toPath().resolve(name);
    }

    /** 결과를 한 줄로 돌려준다. */
    public String reload() {
        try {
            content.read();
            content.parse();
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "설정 파일을 다시 읽지 못했습니다.", e);
            return "§c읽지 못한 파일이 있습니다: " + e.getMessage();
        }
        return "퀘스트 " + content.quests().all().size() + "개, 도감 항목 " + content.entries().all().size() + "개를 다시 읽었습니다.";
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

    public Players players() {
        return players;
    }

    public QuestService quests() {
        return quests;
    }

    public CodexService codex() {
        return codex;
    }

    public StoryService story() {
        return story;
    }

    public PortalService portals() {
        return portals;
    }

    public DialogService dialogs() {
        return dialogs;
    }

    public TalkService talks() {
        return talks;
    }

    public Mobs mobs() {
        return mobs;
    }

    public NpcService npcs() {
        return npcs;
    }

    public Editor editor() {
        return editor;
    }
}
