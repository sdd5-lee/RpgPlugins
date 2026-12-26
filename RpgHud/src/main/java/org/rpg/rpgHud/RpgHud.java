package org.rpg.rpgHud;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgCore.api.ActionBar;
import org.rpg.rpgCore.api.ItemFrames;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.ElementType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgHud.command.HudAdminCommand;
import org.rpg.rpgHud.command.MenuCommand;
import org.rpg.rpgHud.command.PackCommand;
import org.rpg.rpgHud.draw.HudPainter;
import org.rpg.rpgHud.draw.Sprites;
import org.rpg.rpgHud.draw.TextWidth;
import org.rpg.rpgHud.menu.CraftSlots;
import org.rpg.rpgHud.pack.PackFiles;
import org.rpg.rpgHud.pack.PackService;
import org.rpg.rpgHud.pack.Pictures;
import org.rpg.rpgHud.view.BuffNotice;
import org.rpg.rpgHud.view.ExpBar;
import org.rpg.rpgHud.view.MonsterBars;
import org.rpg.rpgHud.view.Monsters;
import org.rpg.rpgHud.view.PlayerHud;
import org.rpg.rpgHud.view.Screen;
import org.rpg.rpgHud.view.TargetHud;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.stream.Stream;

/** 내 체력, 몬스터의 체력, 버프를 화면에 보여 준다. 그림은 리소스팩으로 보내고, 받지 않은 유저에게는 글자로 보여 준다. */
public final class RpgHud extends JavaPlugin implements Listener {

    private static final String PNG = ".png";

    private TextWidth widths;
    private Screen screen;
    private PackService pack;
    private HudSettings settings;
    private ExpBar expBar;
    private CraftSlots craftSlots;
    private PlayerHud playerHud;
    private TargetHud targetHud;
    private MonsterBars monsterBars;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = HudSettings.read(getConfig(), ignored -> { });
        try {
            Files.createDirectories(icons());
            Files.createDirectories(images());
            try (InputStream table = getResource("widths.bin")) {
                widths = TextWidth.load(table);
            }
            List<String> problems = new ArrayList<>();
            Sprites sprites = readSprites(problems);
            problems.forEach(getLogger()::warning);
            pack = new PackService(this, settings.pack(), write(sprites));
            screen = new Screen(new HudPainter(sprites, widths), pack::hasPack);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "리소스팩을 만들 수 없어 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        RpgStatApi stats = getServer().getServicesManager().load(RpgStatApi.class);
        RpgCoreApi core = getServer().getServicesManager().load(RpgCoreApi.class);
        Monsters monsters = new Monsters();
        expBar = new ExpBar(stats, screen, settings);
        craftSlots = new CraftSlots(this, core, pack::hasPack, settings);
        playerHud = new PlayerHud(stats, screen, new BuffNotice(screen), expBar, settings);
        targetHud = new TargetHud(stats, screen, monsters, settings);
        monsterBars = new MonsterBars(this, screen, monsters, settings);

        ConfigFile config = core.openConfig(getDataFolder().toPath().resolve("config.yml"), this::readConfig);
        addMissingMenu(config);
        config.load(getLogger());
        core.registerSettings(SettingsPage.of(this, core, "화면과 리소스팩", Material.PAINTING, "rpghud.admin", config, settingFields(),
                "내 체력바, 경험치 바, 편의 메뉴,", "몬스터 체력, 버프 그림, 리소스팩"));

        List.of(this, pack, targetHud, monsterBars, craftSlots).forEach(listener -> getServer().getPluginManager().registerEvents(listener, this));
        register("리소스팩", new PackCommand(pack));
        register("메뉴", new MenuCommand(craftSlots::open));
        register("화면관리", new HudAdminCommand(pack, player -> core.openSettings(player, getName()), this::rebuild));
        ActionBar.setPainter(playerHud::message);
        pack.start();

        Bukkit.getScheduler().runTaskTimer(this, playerHud::tick, 1, PlayerHud.PERIOD);
        Bukkit.getScheduler().runTaskTimer(this, expBar, 1, ExpBar.PERIOD);
        Bukkit.getScheduler().runTaskTimer(this, craftSlots, 1, CraftSlots.PERIOD);
        Bukkit.getScheduler().runTaskTimer(this, monsterBars::tick, 1, MonsterBars.PERIOD);
        Bukkit.getScheduler().runTaskTimer(this, targetHud::tick, 1, TargetHud.PERIOD);
    }

    @Override
    public void onDisable() {
        if (playerHud == null) return;
        ActionBar.setPainter(null);
        ItemFrames.set(false);
        expBar.restore();
        craftSlots.clear();
        targetHud.clear();
        monsterBars.clear();
        pack.stop();
    }

    // ==========================================
    // 리소스팩
    // ==========================================

    /** 관리자가 버프의 이름으로 그림을 넣는 폴더. */
    private Path icons() {
        return getDataFolder().toPath().resolve("icons");
    }

    /** 관리자가 {@link Pictures}의 그림을 바꿀 때 같은 이름으로 넣는 폴더. */
    private Path images() {
        return getDataFolder().toPath().resolve("images");
    }

    private Sprites readSprites(List<String> problems) throws IOException {
        Map<String, byte[]> files = PackFiles.bundled(PackFiles.PACK);
        Pictures pictures = new Pictures(PackFiles.bundled(PackFiles.PICTURES), readPngs(images()), problems::add);
        files.putAll(pictures.files(settings.expBar(), settings.inventoryMenu()));
        return new Sprites(files, readPngs(icons()), widths, problems::add);
    }

    /** 확장자를 뺀 이름과 파일. */
    private static Map<String, byte[]> readPngs(Path folder) throws IOException {
        Map<String, byte[]> custom = new TreeMap<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(file -> file.getFileName().toString().endsWith(PNG)).toList()) {
                String name = file.getFileName().toString();
                custom.put(name.substring(0, name.length() - PNG.length()), Files.readAllBytes(file));
            }
        }
        return custom;
    }

    /** 다른 곳에 올려 쓸 수 있게 파일로도 남긴다. */
    private byte[] write(Sprites sprites) throws IOException {
        byte[] zip = PackFiles.zip(sprites.files());
        Path file = getDataFolder().toPath().resolve("rpg-pack.zip");
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temp, zip);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        return zip;
    }

    private List<String> rebuild() {
        List<String> problems = new ArrayList<>();
        try {
            Sprites sprites = readSprites(problems);
            byte[] zip = write(sprites);
            screen.setPainter(new HudPainter(sprites, widths));
            pack.replace(zip);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return problems;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        playerHud.forget(event.getPlayer());
        targetHud.forget(event.getPlayer());
    }

    // ==========================================
    // 설정과 명령어
    // ==========================================

    private Runnable readConfig(ConfigurationSection yaml, Consumer<String> problems) {
        HudSettings next = HudSettings.read(yaml, problems);
        return () -> {
            boolean redraw = next.expBar() != settings.expBar() || next.inventoryMenu() != settings.inventoryMenu();
            settings = next;
            expBar.configure(next);
            craftSlots.configure(next);
            playerHud.configure(next);
            targetHud.configure(next);
            monsterBars.configure(next);
            pack.configure(next.pack());
            // 등급 테두리는 아이템에 새겨져서, 리소스팩이 없는 유저에게는 설명창이 깨져 보인다
            ItemFrames.set(next.pack().send() && next.pack().required());
            if (redraw) rebuild().forEach(getLogger()::warning);
        };
    }

    /** 편의 메뉴가 생기기 전에 만든 설정 파일에 기본 버튼을 넣는다. */
    private void addMissingMenu(ConfigFile config) {
        if (config.get().isSet(HudSettings.SHORTCUTS) || getConfig().getDefaults() == null) return;
        try {
            config.change(yaml -> yaml.set(HudSettings.SHORTCUTS, getConfig().getDefaults().getList(HudSettings.SHORTCUTS)));
        } catch (IllegalArgumentException e) {
            getLogger().warning("편의 메뉴의 기본 버튼을 넣지 못했습니다. " + e.getMessage());
        }
    }

    private static ElementType shortcut() {
        Map<String, String> icons = new LinkedHashMap<>();
        icons.put("", "없음 (아래의 아이템)");
        Pictures.MENU_ICONS.forEach(icon -> icons.put(icon, icon));
        return new ElementType("버튼", Material.NETHER_STAR, now -> now.getString("name", "이름 없음") + " §8(/" + now.getString("command", "") + ")", now -> List.of(
                Fields.required("name", "이름", "새 버튼"),
                Fields.required("command", "명령어", "스탯", "누른 유저가 실행합니다. /는 빼고 적습니다."),
                Fields.choice("icon", "리소스팩의 그림", "", () -> icons, "images/menu_icons.png의 그림입니다."),
                Fields.material("material", "아이템", Material.PAPER, "그림이 없거나 리소스팩을 받지 않은", "유저에게 보입니다."),
                Fields.lines("lore", "설명")), draft -> {
            draft.set("name", "새 버튼");
            draft.set("command", "스탯");
            draft.set("material", "PAPER");
        });
    }

    private static List<Field> settingFields() {
        return List.of(
                Fields.toggle("player-bar", "내 체력바", true, "화면 아래에 보이는 내 체력입니다."),
                Fields.toggle("exp-bar", "배고픔 자리의 경험치 바", true, "배고픔을 숨기고 그 자리에 경험치를,", "가운데에 레벨을 보여 줍니다.", "바꾸면 리소스팩을 다시 보냅니다."),
                Fields.toggle("inventory-menu", "인벤토리의 메뉴 버튼", true, "인벤토리의 제작 칸을 편의 메뉴로 가는", "버튼으로 바꿉니다. 바꾸면 리소스팩을 다시 보냅니다."),
                Fields.list(HudSettings.SHORTCUTS, "편의 메뉴의 버튼", Material.NETHER_STAR, shortcut(), "/메뉴와 인벤토리의 메뉴 버튼으로 여는 창입니다."),
                Fields.toggle("buff-icons", "버프 그림", true, "핫바 오른쪽의 버프와 디버프입니다."),
                Fields.toggle("buff-notice", "버프가 걸릴 때 안내", true, "글, 소리, 파티클로 알립니다."),
                Fields.toggle("monster-bar.enabled", "몬스터 머리 위 체력바", true, "리소스팩을 받은 유저에게만 보입니다."),
                Fields.integer("monster-bar.seconds", "머리 위 체력바가 남는 시간(초)", 10, 1, 600, "마지막으로 맞은 뒤부터 셉니다."),
                Fields.toggle("target-bar.enabled", "화면 위 상대 정보", true, "상대의 이름, 체력, 걸린 효과입니다."),
                Fields.integer("target-bar.look-range", "바라보면 보이는 거리(블록)", 24, 0, 64, "0이면 싸운 상대만 보입니다."),
                Fields.integer("target-bar.seconds", "싸운 뒤 상대 정보가 남는 시간(초)", 6, 0, 600),
                Fields.toggle("pack.send", "리소스팩 보내기", true, "끄면 모두 글자로 보입니다."),
                Fields.toggle("pack.required", "리소스팩을 꼭 받게 하기", false, "켜면 받지 않은 유저는 들어올 수 없습니다.",
                        "밖에서 접속하는 유저가 잘 받는지", "확인한 뒤에 켜 주세요.", "켜면 장비 설명창의 테두리가 등급마다 달라집니다."),
                Fields.text("pack.address", "리소스팩을 받을 서버 주소", "", "비워 두면 유저가 접속할 때 쓴 주소를 씁니다.", "예: play.example.com:25565"),
                Fields.text("pack.url", "다른 곳에 올린 주소", "", "plugins/RpgHud/rpg-pack.zip을", "다른 곳에 올렸을 때만 적습니다."),
                Fields.text("pack.message", "받을 때 보이는 말", HudSettings.DEFAULT_MESSAGE));
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
