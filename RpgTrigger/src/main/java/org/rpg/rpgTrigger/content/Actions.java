package org.rpg.rpgTrigger.content;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.rpg.rpgCore.api.Entry;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** 할 일의 종류. 여기서 만든 것에, 다른 모듈이 RpgCore에 등록한 보상(아이템, 돈, 경험치 등)을 더해 쓴다. */
public final class Actions {

    public static final String CONSOLE = "command";
    public static final String PLAYER = "player-command";
    public static final String MESSAGE = "message";

    private static final int SECOND = 20;
    private static final double MAX_WAIT = 600;
    private static final int TITLE_FADE = 10;
    private static final int TITLE_STAY = 60;
    private static final String SLOTS = "{player}는 유저 이름, {1}은 명령어 뒤의 첫 번째 값, {all}은 모든 값입니다.";

    /** 할 일 하나를 읽는 법. */
    private record Type(EntryType entry, BiFunction<ConfigurationSection, List<String>, Action> reader) {
    }

    private final RpgCoreApi core;
    private final Predicate<Player> canTravel;
    private final Map<String, Type> own = new LinkedHashMap<>();

    /** @param canTravel 보스전의 이동 금지에 걸리지 않았는지 */
    public Actions(RpgCoreApi core, Predicate<Player> canTravel) {
        this.core = core;
        this.canTravel = canTravel;
        String permission = core.rewardTypes().stream().filter(type -> type.id().equals(CONSOLE)).map(EntryType::permission).findFirst().orElseThrow();
        add(EntryType.of(CONSOLE, "콘솔이 명령어 실행", Material.COMMAND_BLOCK,
                Fields.text("command", "명령어", null, "관리자 권한으로 실행합니다. 유저에게 권한이 없어도 됩니다.", SLOTS,
                        "/tp, /give 같은 기본 명령어는 minecraft:tp처럼 적습니다. EssentialsX에 같은 이름의 명령어가 있습니다.")).withPermission(permission), (section, texts) -> new ConsoleCommand(command(section, texts)));
        add(EntryType.of(PLAYER, "유저가 명령어 실행", Material.PLAYER_HEAD,
                Fields.text("command", "명령어", null, "유저가 직접 친 것과 같습니다. /스킬처럼 창을 여는 명령어에 씁니다.", SLOTS)), (section, texts) -> {
            String command = command(section, texts);
            return context -> runAsPlayer(context.player(), Placeholders.fill(command, context));
        });
        add(EntryType.of(MESSAGE, "채팅 안내", Material.PAPER, Fields.text("text", "문구", null, SLOTS)), (section, texts) -> {
            String text = color(remember(texts, entry(section).text("text")));
            return context -> context.player().sendMessage(Placeholders.fill(text, context));
        });
        add(EntryType.of("title", "화면 가운데 큰 글자", Material.OAK_SIGN,
                Fields.text("title", "큰 글자", "", SLOTS), Fields.text("subtitle", "작은 글자", "")), (section, texts) -> {
            String title = color(remember(texts, section.getString("title", "")));
            String subtitle = color(remember(texts, section.getString("subtitle", "")));
            if (title.isBlank() && subtitle.isBlank()) throw new IllegalArgumentException("큰 글자나 작은 글자를 입력해 주세요");
            return context -> context.player().sendTitle(Placeholders.fill(title, context), Placeholders.fill(subtitle, context), TITLE_FADE, TITLE_STAY, TITLE_FADE);
        });
        add(EntryType.of("sound", "소리", Material.NOTE_BLOCK,
                Fields.required("sound", "소리 이름", "minecraft:entity.player.levelup", "/playsound에 쓰는 이름입니다. 그 유저에게만 들립니다.")), (section, texts) -> {
            String sound = entry(section).text("sound");
            if (NamespacedKey.fromString(sound) == null) throw new IllegalArgumentException("소리 이름이 잘못되었습니다: " + sound);
            return context -> context.player().playSound(context.player().getLocation(), sound, 1, 1);
        });
        add(EntryType.of("teleport", "이동", Material.ENDER_PEARL,
                Fields.place("to", "도착할 곳"),
                Fields.toggle("in-combat", "전투 중에도 이동", false, "꺼 두면 전투가 끝나야 이동합니다.")), (section, texts) -> teleport(section));
        add(EntryType.of("wait", "기다리기", Material.CLOCK,
                Fields.decimal("seconds", "초", 1, 0.5, 0.05, MAX_WAIT, "다음 할 일을 이만큼 늦게 합니다.", "그사이 유저가 나가면 남은 일은 하지 않습니다.")), (section, texts) -> {
            double seconds = section.getDouble("seconds", 1);
            if (!(seconds > 0 && seconds <= MAX_WAIT)) throw new IllegalArgumentException("기다리는 시간은 " + Sections.number(MAX_WAIT) + "초까지입니다");
            return new Action.Wait(Math.max(1, Math.round(seconds * SECOND)));
        });
    }

    private void add(EntryType entry, BiFunction<ConfigurationSection, List<String>, Action> reader) {
        own.put(entry.id(), new Type(entry, reader));
    }

    // ==========================================
    // 창에서 쓰는 것
    // ==========================================

    /** 창에서 고를 수 있는 종류. */
    public Collection<EntryType> types() {
        List<EntryType> result = new ArrayList<>(own.values().stream().map(Type::entry).toList());
        core.rewardTypes().stream().filter(type -> !own.containsKey(type.id())).forEach(result::add);
        return result;
    }

    /** 이 트리거를 고치는 데 더 필요한 권한. 없으면 null. 콘솔 명령어가 든 트리거를 다른 이름으로 복사하거나 옮기지 못하게 한다. */
    public String permission(ConfigurationSection trigger) {
        for (Object raw : Sections.list(trigger, "actions")) {
            String id = raw instanceof Map<?, ?> map ? String.valueOf(map.get("type")) : "";
            for (EntryType type : types()) if (type.id().equals(id) && type.permission() != null) return type.permission();
        }
        return null;
    }

    /** 그 종류를 넣는 데 필요한 권한. 없으면 null. */
    public String permission(String type) {
        return own.get(type).entry().permission();
    }

    // ==========================================
    // 읽기
    // ==========================================

    /** 읽은 할 일과, 명령어 뒤에 꼭 적어야 하는 값의 수. */
    record Parsed(List<Action> actions, int needed) {
    }

    /** @param once 유저마다 한 번만 하는 트리거인지. 스탯 포인트처럼 두 번 주면 안 되는 보상은 이때만 넣을 수 있다 */
    Parsed parse(List<Object> raw, boolean once) {
        List<Action> result = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            try {
                if (!(raw.get(i) instanceof Map<?, ?> map)) throw new IllegalArgumentException("{type: 종류, ...}로 적습니다");
                Type type = own.get(String.valueOf(map.get("type")));
                result.add(type == null ? reward(map, once, i) : type.reader().apply(Sections.fromMap(map), texts));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException((i + 1) + "번째 할 일: " + e.getMessage(), e);
            }
        }
        return new Parsed(List.copyOf(result), texts.stream().mapToInt(Placeholders::needed).max().orElse(0));
    }

    private Action reward(Map<?, ?> map, boolean once, int index) {
        RewardSet reward = core.parseRewards(List.of(map));
        if (!reward.needsSource()) return context -> core.giveRewards(context.player(), reward, context.trigger().id());
        if (!once) throw new IllegalArgumentException("이 보상은 '유저마다 한 번만'을 켠 트리거에만 넣을 수 있습니다");
        return context -> core.claimOnce(context.player(), context.trigger().source() + ":" + index, context.trigger().id(), reward);
    }

    private static Entry entry(ConfigurationSection section) {
        return new Entry(Sections.toMap(section));
    }

    private static String remember(List<String> texts, String text) {
        texts.add(text);
        return text;
    }

    private static String command(ConfigurationSection section, List<String> texts) {
        String text = remember(texts, entry(section).text("command")).strip();
        String command = text.startsWith("/") ? text.substring(1) : text;
        if (command.isBlank()) throw new IllegalArgumentException("명령어가 비어 있습니다");
        return command;
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    // ==========================================
    // 하기
    // ==========================================

    private record ConsoleCommand(String command) implements Action {
        @Override
        public String problem(Context context) {
            String unsafe = Placeholders.unsafe(command, context.args());
            return unsafe == null ? null : "쓸 수 없는 값입니다: " + unsafe;
        }

        @Override
        public void run(Context context) {
            String filled = Placeholders.fill(command, context);
            if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), filled)) throw new Failure("없는 명령어입니다: /" + filled);
        }
    }

    /** 보스전 중 이동 금지처럼 직접 입력한 명령어에 거는 제한을 트리거로 피하지 못하게, 입력했을 때와 같은 이벤트를 먼저 부른다. */
    private static void runAsPlayer(Player player, String command) {
        PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(player, "/" + command);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;
        String text = event.getMessage().substring(1);
        if (!Bukkit.dispatchCommand(event.getPlayer(), text)) throw new Action.Failure("없는 명령어입니다: /" + text);
    }

    private Action teleport(ConfigurationSection section) {
        ConfigurationSection to = section.getConfigurationSection("to");
        String world = to == null ? null : to.getString("world");
        if (world == null) throw new IllegalArgumentException("도착할 곳을 정해 주세요");
        boolean inCombat = section.getBoolean("in-combat");
        return new Action() {
            @Override
            public String problem(Context context) {
                Player player = context.player();
                if (Bukkit.getWorld(world) == null) return "아직 준비 중인 곳입니다.";
                if (!inCombat && core.isInCombat(player)) return "전투 중에는 이동할 수 없습니다. (" + core.combatSecondsLeft(player) + "초)";
                return canTravel.test(player) ? null : "보스전에서는 이동할 수 없습니다.";
            }

            @Override
            public void run(Context context) {
                World target = Bukkit.getWorld(world);
                context.player().teleport(new Location(target, to.getDouble("x"), to.getDouble("y"), to.getDouble("z"),
                        (float) to.getDouble("yaw"), (float) to.getDouble("pitch")));
            }
        };
    }
}
