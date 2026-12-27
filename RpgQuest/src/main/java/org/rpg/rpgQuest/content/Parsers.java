package org.rpg.rpgQuest.content;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 설정 파일에 적힌 항목 하나를 읽고 검사한다. 잘못된 값이면 IllegalArgumentException을 던진다. */
final class Parsers {

    /** 창 하나에 들어가는 만큼. */
    private static final int MAX_WARPS = 54;
    private static final int MAX_COOLDOWN = 86_400;
    /** 인물과 대화의 actions에 쓸 수 있는 것. 말을 걸 때마다 실행하므로, 되풀이해서 받으면 안 되는 보상은 막는다. */
    private static final Set<String> REPEATABLE = Set.of("codex", "world", "faction-menu", "message", "command");
    private static final double PLACE_RADIUS = 10;
    private static final double PORTAL_RADIUS = 2;

    private final RpgCoreApi core;
    private final Content content;

    Parsers(RpgCoreApi core, Content content) {
        this.core = core;
        this.content = content;
    }

    Place place(String id, ConfigurationSection section) {
        return new Place(id, Yaml.text(section, "name"), Spot.read(section, "at", PLACE_RADIUS));
    }

    RpgWorld world(String id, ConfigurationSection section) {
        return new RpgWorld(id, Yaml.text(section, "name"), Yaml.icon(section, Material.GRASS_BLOCK), section.getString("levels", ""),
                section.getBoolean("open"), section.getBoolean("ember"), Area.readAll(section, "areas"), Spot.read(section, "arrival", 1),
                section.getBoolean("complete.monsters"), section.getBoolean("complete.boss"), Yaml.rewards(core, section.getList("complete-rewards")));
    }

    Portal portal(String id, ConfigurationSection section) {
        return new Portal(id, Yaml.required(section, "to", "세계", content.worlds()), Spot.read(section, "at", PORTAL_RADIUS));
    }

    Faction faction(String id, ConfigurationSection section) {
        return new Faction(id, Yaml.text(section, "name"), Yaml.icon(section, Material.WHITE_BANNER), Yaml.lines(section, "description"),
                Set.copyOf(section.getStringList("mobs")), section.getString("boss"));
    }

    Npc npc(String id, ConfigurationSection section) {
        if (Quest.RESERVED.contains(id)) throw new IllegalArgumentException("인물의 이름으로 쓸 수 없습니다: " + id);
        List<Npc.Talk> talks = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("talk")) {
            ConfigurationSection talk = Sections.fromMap(raw);
            talks.add(new Npc.Talk(Yaml.conditions(core, talk.getList("conditions")), Yaml.lines(talk, "lines"), actions(talk)));
        }
        List<Warp> warps = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("warps")) warps.add(warp(Sections.fromMap(raw)));
        if (warps.size() > MAX_WARPS) throw new IllegalArgumentException("이동할 곳은 " + MAX_WARPS + "개까지 넣을 수 있습니다");
        List<?> visible = section.getList("visible");
        return new Npc(id, Yaml.text(section, "name"), List.copyOf(talks), visible == null || visible.isEmpty() ? null : core.parseConditions(visible),
                List.copyOf(warps), actions(section), Yaml.whole(section, "cooldown", 0, 0, MAX_COOLDOWN), Spot.read(section, "at", 1), skin(section));
    }

    private Warp warp(ConfigurationSection section) {
        Spot at = Spot.read(section, "at", 1);
        if (at == null) throw new IllegalArgumentException("도착할 곳을 정해 주세요");
        return new Warp(Yaml.text(section, "name"), Yaml.icon(section, Material.ENDER_PEARL), at, Yaml.conditions(core, section.getList("conditions")));
    }

    private RewardSet actions(ConfigurationSection section) {
        List<?> actions = section.getList("actions");
        if (actions != null) actions.forEach(Parsers::requireRepeatable);
        return Yaml.rewards(core, actions);
    }

    private static String skin(ConfigurationSection section) {
        String skin = section.getString("skin", "");
        if (skin.isEmpty()) return null;
        if (!skin.matches("[A-Za-z0-9_]{1,16}")) throw new IllegalArgumentException("스킨에는 마인크래프트 계정의 이름을 씁니다: " + skin);
        return skin;
    }

    private static void requireRepeatable(Object action) {
        Object type = action instanceof Map<?, ?> map ? map.get("type") : null;
        if (!REPEATABLE.contains(String.valueOf(type))) {
            throw new IllegalArgumentException("대화가 끝날 때 할 일에는 " + type + "을(를) 쓸 수 없습니다. 말을 걸 때마다 받게 됩니다. 한 번만 주는 보상은 퀘스트에 넣어 주세요.");
        }
    }

    CodexGroup group(String id, ConfigurationSection section) {
        return new CodexGroup(id, Yaml.text(section, "name"), Yaml.icon(section, Material.BOOK), Yaml.reference(section, "world", "세계", content.worlds()),
                Stage.readAll(section, "stages", core, content.names()::rewards));
    }

    CodexEntry entry(String id, ConfigurationSection section) {
        String group = Yaml.required(section, "group", "도감 묶음", content.groups());
        CodexEntry.Kind kind = CodexEntry.Kind.find(section.getString("kind", CodexEntry.Kind.STORY.id()));
        CodexEntry.Trigger trigger = section.contains("open") ? CodexEntry.Trigger.find(section.getString("open")) : kind.trigger();
        String target = trigger == CodexEntry.Trigger.CONDITION ? null : section.getString("target", id);
        if (trigger == CodexEntry.Trigger.PLACE && !content.places().exists(target)) throw new IllegalArgumentException("없는 장소입니다: " + target);
        if (trigger == CodexEntry.Trigger.NPC && !content.npcs().exists(target)) throw new IllegalArgumentException("없는 인물입니다: " + target);
        List<?> conditions = section.getList("conditions");
        if (trigger == CodexEntry.Trigger.CONDITION && (conditions == null || conditions.isEmpty())) {
            throw new IllegalArgumentException("조건으로 여는 항목에는 조건이 필요합니다");
        }
        return new CodexEntry(id, group, kind, Yaml.text(section, "name"), Yaml.icon(section, kind.icon()), trigger, target,
                Yaml.conditions(core, conditions), Yaml.reference(section, "clue-place", "장소", content.places()),
                section.getString("clue", "").isEmpty() ? null : Yaml.text(section, "clue"), section.getBoolean("hidden"), Yaml.lines(section, "text"));
    }

    // ==========================================
    // 퀘스트
    // ==========================================

    Quest quest(String id, ConfigurationSection section) {
        List<String> after = section.getStringList("after");
        for (String previous : after) {
            if (!content.quests().exists(previous)) throw new IllegalArgumentException("없는 앞 퀘스트입니다: " + previous);
            if (content.comesAfter(previous, id)) {
                throw new IllegalArgumentException(content.names().quest(previous) + "은(는) 이 퀘스트보다 뒤에 있어서 앞 퀘스트로 이을 수 없습니다");
            }
        }
        String from = section.getString("giver", Quest.MENU);
        boolean auto = from.equals(Quest.AUTO);
        String giver = auto || from.equals(Quest.MENU) ? null : from;
        if (giver != null && !content.npcs().exists(giver)) throw new IllegalArgumentException("없는 인물입니다: " + giver);

        String to = section.getString("turn-in", Quest.SAME);
        if (to.equals(Quest.SAME)) to = giver == null ? Quest.MENU : giver;
        Quest.Finish finish = switch (to) {
            case Quest.MENU -> Quest.Finish.MENU;
            case Quest.AUTO -> Quest.Finish.AUTO;
            default -> Quest.Finish.NPC;
        };
        if (finish == Quest.Finish.NPC && !content.npcs().exists(to)) throw new IllegalArgumentException("없는 인물입니다: " + to);

        List<Objective> objectives = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (Map<?, ?> raw : section.getMapList("objectives")) {
            Objective objective = objective(Sections.fromMap(raw), raw);
            if (!keys.add(objective.key())) throw new IllegalArgumentException("같은 목표가 두 번 있습니다. 개수를 늘려 주세요");
            objectives.add(objective);
        }
        List<?> rewards = section.getList("rewards");
        return new Quest(id, Yaml.text(section, "name"), Quest.Kind.find(section.getString("kind", Quest.Kind.SIDE.id())), Yaml.whole(section, "level", 1, 1, 1000),
                List.copyOf(after), auto, giver, finish, finish == Quest.Finish.NPC ? to : null, Yaml.conditions(core, section.getList("conditions")),
                Yaml.lines(section, "description"), Yaml.lines(section, "offer"), Yaml.lines(section, "progress"), Yaml.lines(section, "complete"),
                List.copyOf(objectives), Yaml.rewards(core, rewards), content.names().rewards(rewards));
    }

    private Objective objective(ConfigurationSection section, Map<?, ?> raw) {
        String text = section.getString("text", "").isEmpty() ? null : Yaml.text(section, "text");
        int amount = Yaml.whole(section, "amount", 1, 1, 1_000_000);
        return switch (Objective.Type.find(section.getString("type", ""))) {
            case KILL -> new Objective.Kill(Set.copyOf(section.getStringList("mobs")), Yaml.whole(section, "min-level", 1, 1, 1000),
                    section.getBoolean("elite"), amount, text);
            case BOSS -> new Objective.Boss(Yaml.text(section, "boss"), amount, text);
            case ITEM -> {
                String item = Yaml.text(section, "item");
                core.createItems(item, 1); // 없는 아이템이면 여기서 거절한다
                yield new Objective.Item(item, amount, text);
            }
            case VISIT -> new Objective.Visit(Yaml.required(section, "place", "장소", content.places()), text);
            case TALK -> new Objective.Talk(Yaml.required(section, "npc", "인물", content.npcs()), Yaml.lines(section, "lines"), text);
            case CHECK -> {
                if (!(raw.get("condition") instanceof Map<?, ?> source)) throw new IllegalArgumentException("조건을 정해 주세요");
                Condition condition = core.parseConditions(List.of(source)).conditions().getFirst();
                Map<String, Object> sorted = new TreeMap<>();
                source.forEach((key, value) -> sorted.put(String.valueOf(key), value));
                yield new Objective.Check(condition, sorted.toString(), text);
            }
        };
    }
}
