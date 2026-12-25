package org.rpg.rpgQuest.content;

import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 설정에 적은 이름을 화면에 보일 이름과 문구로 바꾼다. */
public final class Names {

    private final RpgCoreApi core;
    private final Content content;

    Names(RpgCoreApi core, Content content) {
        this.core = core;
        this.content = content;
    }

    public static String plain(String text) {
        return ChatColor.stripColor(Yaml.color(text));
    }

    public String npc(String id) {
        return Content.nameOr(content.npcs().get(id), Npc::name, id);
    }

    public String place(String id) {
        return Content.nameOr(content.places().get(id), Place::name, id);
    }

    public String world(String id) {
        return Content.nameOr(content.worlds().get(id), RpgWorld::name, id);
    }

    public String faction(String id) {
        return Content.nameOr(content.factions().get(id), Faction::name, id);
    }

    public String group(String id) {
        return Content.nameOr(content.groups().get(id), CodexGroup::name, id);
    }

    public String entry(String id) {
        return Content.nameOr(content.entries().get(id), CodexEntry::name, id);
    }

    public String quest(String id) {
        return Content.nameOr(content.quests().get(id), Quest::name, id);
    }

    /** 몬스터와 보스의 이름은 도감에 있다. */
    public String mob(String id) {
        return target(CodexEntry.Trigger.MOB, id);
    }

    public String boss(String id) {
        return target(CodexEntry.Trigger.BOSS, id);
    }

    private String target(CodexEntry.Trigger trigger, String id) {
        for (CodexEntry entry : content.entries().all()) {
            if (entry.trigger() == trigger && entry.kind() != CodexEntry.Kind.STORY && entry.target().equals(id)) return entry.name();
        }
        return id;
    }

    public String item(String id) {
        try {
            ItemStack item = core.createItems(id, 1).getFirst();
            ItemMeta meta = item.getItemMeta();
            if (meta != null && meta.hasDisplayName()) return ChatColor.stripColor(meta.getDisplayName());
            return item.getType().getKey().getKey().replace('_', ' ');
        } catch (IllegalArgumentException e) {
            return id;
        }
    }

    // ==========================================
    // 문구
    // ==========================================

    public String objective(Objective objective) {
        if (objective.text() != null) return objective.text();
        return switch (objective) {
            case Objective.Kill kill -> {
                String who = kill.mobs().isEmpty() ? kill.elite() ? "정예 몬스터" : "몬스터" : String.join(", ", kill.mobs().stream().map(this::mob).sorted().toList());
                yield (kill.minLevel() > 1 ? kill.minLevel() + "레벨 이상 " : "") + who + " 처치";
            }
            case Objective.Boss boss -> boss(boss.boss()) + " 처치";
            case Objective.Item item -> item(item.item()) + " 가져가기";
            case Objective.Visit visit -> place(visit.place()) + " 찾아가기";
            case Objective.Talk talk -> npc(talk.npc()) + "와(과) 대화하기";
            case Objective.Check check -> check.source();
        };
    }

    /** 보상을 한 줄씩. 문구를 만들 수 없는 것은 뺀다. */
    public List<String> rewards(List<?> raw) {
        List<String> result = new ArrayList<>();
        if (raw == null) return result;
        for (Object reward : raw) {
            if (!(reward instanceof Map<?, ?> map)) continue;
            String amount = String.valueOf(map.get("amount"));
            String text = switch (String.valueOf(map.get("type"))) {
                case "exp" -> "경험치 " + amount;
                case "money" -> amount + "원";
                case "stat-points" -> "스탯 포인트 " + amount;
                case "luck" -> "행운 +" + amount;
                case "world" -> world(String.valueOf(map.get("world"))) + "(으)로 가는 길";
                case "codex" -> "도감: " + entry(String.valueOf(map.get("entry")));
                case "item" -> item(String.valueOf(map.get("item"))) + (map.get("amount") == null ? "" : " " + amount + "개");
                default -> null;
            };
            if (text != null) result.add(text);
        }
        return result;
    }
}
