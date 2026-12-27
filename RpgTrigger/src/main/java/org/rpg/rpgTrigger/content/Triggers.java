package org.rpg.rpgTrigger.content;

import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * triggers.yml에서 읽은 트리거. 끈 것은 찾을 때 나오지 않는다.
 *
 * @param all      종류와 이름으로 찾는다. 끈 것도 들어 있다
 * @param commands 명령어(소문자)로 찾는다. 다른 이름도 들어 있다
 * @param clicks   블록의 자리로 찾는다
 */
public record Triggers(Map<Kind, Map<String, Trigger>> all, Map<String, CommandTrigger> commands,
                       Map<BlockSpot, List<ClickTrigger>> clicks, List<AreaTrigger> areas) {

    public static final String DEFAULT_DENIED = "&c아직 쓸 수 없습니다. 필요: {reason}";
    public static final int MAX_COOLDOWN = 30 * 24 * 60 * 60;
    public static final Triggers EMPTY = new Triggers(Map.of(), Map.of(), Map.of(), List.of());
    /** 게임 안에서 새로 만드는 트리거의 이름과 명령어. */
    public static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}_-]+");

    /** @param usage 값을 덜 적었을 때 보여 줄 쓰는 법. 비어 있으면 저절로 만든다 */
    public record CommandTrigger(Trigger trigger, String usage) {
    }

    /** @param keepUse 문이 열리거나 버튼이 눌리는 원래 동작도 그대로 둘지 */
    public record ClickTrigger(Trigger trigger, boolean left, boolean right, boolean keepUse) {
    }

    public record AreaTrigger(Trigger trigger, Area area) {
    }

    /** 없으면 null. */
    public Trigger find(Kind kind, String id) {
        return all.getOrDefault(kind, Map.of()).get(id);
    }

    /**
     * 잘못된 트리거는 알리고 뺀다.
     *
     * @param isFree 다른 플러그인이 쓰지 않는 명령어인지
     */
    public static Triggers read(ConfigurationSection yaml, RpgCoreApi core, Actions actions, Predicate<String> isFree, Consumer<String> problems) {
        Triggers result = new Triggers(new HashMap<>(), new HashMap<>(), new HashMap<>(), new ArrayList<>());
        for (Kind kind : Kind.values()) {
            Map<String, Trigger> found = new LinkedHashMap<>();
            result.all.put(kind, found);
            ConfigurationSection group = yaml.getConfigurationSection(kind.key());
            if (group == null) continue;
            for (String id : group.getKeys(false)) {
                try {
                    ConfigurationSection section = group.getConfigurationSection(id);
                    if (section == null) throw new IllegalArgumentException("형식이 잘못되었습니다");
                    Trigger trigger = trigger(kind, id, section, core, actions);
                    result.index(trigger, section, isFree);
                    found.put(id, trigger);
                } catch (IllegalArgumentException e) {
                    problems.accept(kind.label() + " " + id + ": " + e.getMessage());
                }
            }
        }
        return result;
    }

    private static Trigger trigger(Kind kind, String id, ConfigurationSection section, RpgCoreApi core, Actions actions) {
        boolean once = section.getBoolean("once");
        Actions.Parsed parsed = actions.parse(Sections.list(section, "actions"), once);
        if (kind != Kind.COMMAND && parsed.needed() > 0) throw new IllegalArgumentException("{1}과 {all}은 명령어 트리거에서만 쓸 수 있습니다");
        // 적었는데 목록이 아니면 조건 없이 통과시키지 않고 거절하게 한다
        ConditionSet conditions = section.contains("conditions") ? core.parseConditions(section.getList("conditions")) : new ConditionSet(List.of());
        int cooldown = section.getInt("cooldown");
        if (cooldown < 0 || cooldown > MAX_COOLDOWN) throw new IllegalArgumentException("다시 쓰기까지의 시간은 0초부터 " + MAX_COOLDOWN + "초까지입니다");
        return new Trigger(kind, id, parsed.actions(), conditions, cooldown, once,
                ChatColor.translateAlternateColorCodes('&', section.getString("denied", DEFAULT_DENIED)), parsed.needed());
    }

    /** 끈 트리거도 모양은 검사한다. */
    private void index(Trigger trigger, ConfigurationSection section, Predicate<String> isFree) {
        boolean enabled = section.getBoolean("enabled", true);
        switch (trigger.kind()) {
            case COMMAND -> {
                CommandTrigger command = new CommandTrigger(trigger, ChatColor.translateAlternateColorCodes('&', section.getString("usage", "")));
                List<String> names = new ArrayList<>(List.of(trigger.id()));
                names.addAll(section.getStringList("aliases"));
                names = names.stream().map(name -> name.toLowerCase(Locale.ROOT)).distinct().toList();
                for (String name : names) {
                    if (!NAME.matcher(name).matches()) throw new IllegalArgumentException("명령어에는 글자, 숫자, -, _만 쓸 수 있습니다: " + name);
                    if (!isFree.test(name)) throw new IllegalArgumentException("서버나 다른 플러그인이 이미 쓰는 명령어입니다: /" + name);
                    if (commands.containsKey(name)) throw new IllegalArgumentException("다른 트리거가 이미 쓰는 명령어입니다: /" + name);
                }
                if (enabled) names.forEach(name -> commands.put(name, command));
            }
            case CLICK -> {
                String button = section.getString("click", "right");
                if (!List.of("right", "left", "both").contains(button)) throw new IllegalArgumentException("click에는 right, left, both를 씁니다");
                ClickTrigger click = new ClickTrigger(trigger, !button.equals("right"), !button.equals("left"), section.getBoolean("keep-use"));
                List<BlockSpot> spots = section.getMapList("blocks").stream().map(raw -> BlockSpot.read(Sections.fromMap(raw))).distinct().toList();
                if (enabled) spots.forEach(spot -> clicks.computeIfAbsent(spot, key -> new ArrayList<>()).add(click));
            }
            case AREA -> {
                ConfigurationSection area = section.getConfigurationSection("area");
                if (area == null) return; // 창에서 이름부터 만들고 나중에 정한다
                AreaTrigger entry = new AreaTrigger(trigger, Area.read(area));
                if (enabled) areas.add(entry);
            }
        }
    }
}
