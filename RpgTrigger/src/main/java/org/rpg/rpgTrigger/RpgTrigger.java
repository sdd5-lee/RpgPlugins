package org.rpg.rpgTrigger;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgTrigger.content.Actions;
import org.rpg.rpgTrigger.content.Triggers;
import org.rpg.rpgTrigger.edit.TriggerCommand;
import org.rpg.rpgTrigger.edit.TriggerEditor;
import org.rpg.rpgTrigger.run.AreaWand;
import org.rpg.rpgTrigger.run.AreaWatcher;
import org.rpg.rpgTrigger.run.CommandRegistry;
import org.rpg.rpgTrigger.run.CustomCommand;
import org.rpg.rpgTrigger.run.TriggerListener;
import org.rpg.rpgTrigger.run.TriggerRunner;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.logging.Level;

/** 운영자가 게임 안에서 새 명령어를 만들고, 블록 클릭과 구역에 할 일을 붙이는 플러그인. */
public final class RpgTrigger extends JavaPlugin {

    public static final String PERMISSION = "rpgtrigger.admin";

    private static final String FILE = "triggers.yml";

    private RpgCoreApi core;
    private TriggerRunner runner;
    private AreaWatcher watcher;
    private CommandRegistry registry;
    private TriggerEditor editor;
    private Triggers triggers = Triggers.EMPTY;

    @Override
    public void onEnable() {
        core = getServer().getServicesManager().load(RpgCoreApi.class);
        watcher = new AreaWatcher(() -> triggers.areas());
        runner = new TriggerRunner(this, core, watcher::settle);
        try {
            registry = new CommandRegistry(this, new CustomCommand(() -> triggers.commands(), runner));
        } catch (ReflectiveOperationException e) {
            getLogger().log(Level.SEVERE, "이 서버에서는 명령어를 새로 넣을 수 없어 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Path file = getDataFolder().toPath().resolve(FILE);
        if (!Files.exists(file)) saveResource(FILE, false);
        PluginCommand command = getCommand("트리거");
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: 트리거");
        TriggerCommand executor = new TriggerCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        // 다른 모듈이 조건, 보상, 명령어를 모두 등록한 뒤에 읽는다
        Bukkit.getScheduler().runTask(this, () -> start(file));
    }

    private void start(Path file) {
        Predicate<Player> canTravel = player -> true;
        // 다른 플러그인의 클래스를 쓰므로 있을 때만 불러온다
        if (getServer().getPluginManager().isPluginEnabled("RpgStat")) canTravel = StatLink.travel(this);
        Actions actions = new Actions(core, canTravel);
        ConfigFile config = core.openConfig(file, (yaml, problems) -> {
            Triggers next = Triggers.read(yaml, core, actions, registry::isFree, problems);
            return () -> use(next);
        });
        config.load(getLogger());
        AreaWand wand = new AreaWand(this);
        editor = new TriggerEditor(this, core, actions, config, wand);
        core.registerSettings(editor.page());
        getServer().getPluginManager().registerEvents(new TriggerListener(() -> triggers.clicks(), runner, watcher, wand,
                (player, trigger) -> editor.open(player, trigger.kind(), trigger.id())), this);
        Bukkit.getScheduler().runTaskTimer(this, () -> List.copyOf(Bukkit.getOnlinePlayers())
                .forEach(player -> watcher.tick(player, trigger -> runner.start(player, trigger, List.of()))), 1, 1);
    }

    private void use(Triggers next) {
        triggers = next;
        registry.use(next.commands().keySet());
        // 고치는 관리자가 서 있는 구역이 바로 움직이지 않게 한다
        Bukkit.getOnlinePlayers().forEach(watcher::settle);
    }

    @Override
    public void onDisable() {
        if (registry != null) registry.use(Set.of());
    }

    public RpgCoreApi core() {
        return core;
    }

    public TriggerRunner runner() {
        return runner;
    }

    public Triggers triggers() {
        return triggers;
    }

    /** 서버가 다 켜지기 전에는 null. */
    public TriggerEditor editor() {
        return editor;
    }

    private static final class StatLink {
        private static Predicate<Player> travel(JavaPlugin plugin) {
            RpgStatApi stats = plugin.getServer().getServicesManager().load(RpgStatApi.class);
            return stats == null ? player -> true : stats::canTravel;
        }
    }
}
