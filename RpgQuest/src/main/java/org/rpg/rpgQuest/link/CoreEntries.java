package org.rpg.rpgQuest.link;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.api.Entry;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgQuest.api.Ending;
import org.rpg.rpgQuest.codex.CodexService;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Names;
import org.rpg.rpgQuest.content.Quest;
import org.rpg.rpgQuest.content.RpgWorld;
import org.rpg.rpgQuest.player.Players;
import org.rpg.rpgQuest.player.Progress.Log;
import org.rpg.rpgQuest.quest.QuestService;
import org.rpg.rpgQuest.story.StoryService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** 다른 모듈의 설정에서도 쓸 수 있는 조건과 보상. */
public final class CoreEntries {

    /** 종족이나 결말을 가리지 않을 때. */
    private static final String ANY = "any";

    private final Content content;
    private final Players players;
    private final QuestService quests;
    private final CodexService codex;
    private final StoryService story;

    public CoreEntries(Content content, Players players, QuestService quests, CodexService codex, StoryService story) {
        this.content = content;
        this.players = players;
        this.quests = quests;
        this.codex = codex;
        this.story = story;
    }

    /** 여기서는 이름이 파일에 있는지만 본다. 항목의 내용은 쓸 때 찾으므로 게임 안에서 고쳐도 바로 적용된다. */
    public void register(RpgCoreApi core, Consumer<Player> openFactionMenu) {
        Names names = content.names();
        core.registerCondition(EntryType.of("quest", "퀘스트", Material.WRITABLE_BOOK, one("quest", "퀘스트", content.quests(), names::quest),
                Fields.choice("state", "상태", "done", () -> Fields.options("done", "끝냄", "active", "진행 중", "ready", "목표를 모두 채움"))), entry -> {
            String id = reference(entry, "quest", "퀘스트", content.quests());
            String state = entry.has("state") ? entry.text("state") : "done";
            return switch (state) {
                case "done" -> condition(player -> quests.isDone(player, id), player -> "퀘스트 완료: " + names.quest(id));
                case "active" -> condition(player -> quests.isActive(player, id), player -> "퀘스트 진행 중: " + names.quest(id));
                case "ready" -> condition(player -> {
                    Quest quest = content.quests().get(id);
                    return quest != null && quests.isReady(player, quest);
                }, player -> "퀘스트의 목표를 모두 채움: " + names.quest(id));
                default -> throw new IllegalArgumentException("state에는 done, active, ready 중 하나를 씁니다: " + state);
            };
        });
        core.registerCondition(EntryType.of("world", "세계가 열림", Material.GRASS_BLOCK, one("world", "세계", content.worlds(), names::world)), entry -> {
            String id = reference(entry, "world", "세계", content.worlds());
            return condition(player -> {
                RpgWorld world = content.worlds().get(id);
                return world != null && story.isOpen(player, world);
            }, player -> "세계 " + names.world(id) + "이(가) 열림");
        });
        core.registerCondition(EntryType.of("world-complete", "세계를 완성함", Material.BEACON, one("world", "세계", content.worlds(), names::world)), entry -> {
            String id = reference(entry, "world", "세계", content.worlds());
            return condition(player -> story.isComplete(player, id), player -> "세계 " + names.world(id) + " 완성");
        });
        core.registerCondition(EntryType.of("ember", "불씨를 끔", Material.CAMPFIRE,
                Fields.choice("world", "세계", ANY, () -> {
                    Map<String, String> options = Fields.options(ANY, "아무 세계나");
                    content.emberWorlds().forEach(world -> options.put(world.id(), world.name()));
                    return options;
                }), Fields.integer("min", "끈 개수", 1, 1, 100, "세계를 고르지 않았을 때 셉니다.")), entry -> {
            int min = entry.has("min") ? entry.amount("min", 1) : 1;
            if (!entry.has("world") || entry.text("world").equals(ANY)) {
                return condition(player -> story.countEmbers(List.of(player)) >= min,
                        player -> "불씨 " + min + "개 끄기 (지금 " + story.countEmbers(List.of(player)) + "개)");
            }
            String id = reference(entry, "world", "세계", content.worlds());
            return condition(player -> players.get(player).has(Log.EMBERS, id), player -> names.world(id) + "의 불씨 끄기");
        });
        core.registerCondition(EntryType.of("faction", "종족의 편", Material.WHITE_BANNER, Fields.choice("faction", "종족", ANY, () -> {
            Map<String, String> options = Fields.options(ANY, "아무 종족이나");
            options.putAll(labels(content.factions(), names::faction));
            return options;
        })), entry -> {
            if (!entry.has("faction") || entry.text("faction").equals(ANY)) return condition(player -> story.faction(player) != null, player -> "종족을 고름");
            String id = reference(entry, "faction", "종족", content.factions());
            return condition(player -> story.faction(player) != null && story.faction(player).id().equals(id), player -> names.faction(id) + "의 편");
        });
        core.registerCondition(EntryType.of("codex", "도감을 엶", Material.KNOWLEDGE_BOOK, one("entry", "도감 항목", content.entries(), names::entry)), entry -> {
            String id = reference(entry, "entry", "도감 항목", content.entries());
            return condition(player -> players.get(player).has(Log.CODEX, id), player -> "도감: " + names.entry(id));
        });
        core.registerCondition(EntryType.of("place", "장소를 발견함", Material.COMPASS, one("place", "장소", content.places(), names::place)), entry -> {
            String id = reference(entry, "place", "장소", content.places());
            return condition(player -> players.get(player).has(Log.PLACES, id), player -> names.place(id) + " 발견");
        });
        core.registerCondition(EntryType.of("ending", "결말을 봄", Material.NETHER_STAR, Fields.choice("ending", "결말", ANY,
                () -> Fields.options(ANY, "아무 결말이나", Ending.REBIRTH.id(), "결말 1: 시간이 되돌아감", Ending.HERO.id(), "결말 2: 세계를 구함"))), entry -> {
            if (!entry.has("ending") || entry.text("ending").equals(ANY)) return condition(player -> !players.get(player).all(Log.ENDINGS).isEmpty(), player -> "결말 하나를 봄");
            Ending ending = Ending.find(entry.text("ending"));
            if (ending == null) throw new IllegalArgumentException("ending에는 rebirth나 hero를 씁니다");
            return condition(player -> players.get(player).has(Log.ENDINGS, ending.id()),
                    player -> ending == Ending.HERO ? "세계를 구한 결말을 봄" : "시간이 되돌아간 결말을 봄");
        });

        core.registerReward(EntryType.of("world", "세계 열기", Material.GRASS_BLOCK, one("world", "세계", content.worlds(), names::world)), entry -> {
            String id = reference(entry, "world", "세계", content.worlds());
            return (player, context) -> {
                RpgWorld world = content.worlds().get(id);
                if (world == null) throw new IllegalStateException("세계를 읽지 못해 열지 않았습니다: " + id);
                story.openWorld(player, world);
            };
        });
        core.registerReward(EntryType.of("codex", "도감 열기", Material.KNOWLEDGE_BOOK, one("entry", "도감 항목", content.entries(), names::entry)), entry -> {
            String id = reference(entry, "entry", "도감 항목", content.entries());
            return (player, context) -> {
                CodexEntry found = content.entries().get(id);
                if (found == null) throw new IllegalStateException("도감 항목을 읽지 못해 열지 않았습니다: " + id);
                codex.open(player, found);
            };
        });
        core.registerReward(EntryType.of("luck", "영구 행운", Material.RABBIT_FOOT,
                Fields.integer("amount", "행운", 1, 1, 100, "한 번만 주는 보상에만 넣을 수 있습니다.")), entry -> {
            int amount = entry.amount("amount", 1);
            return new Reward() {
                @Override
                public void give(Player player, Context context) {
                    story.addLuck(player, context.source(), amount);
                }

                @Override
                public boolean needsSource() {
                    return true;
                }
            };
        });
        core.registerReward(EntryType.of("faction-menu", "종족 고르기 창", Material.WHITE_BANNER), entry -> (player, context) -> openFactionMenu.accept(player));
    }

    /** 그때그때 있는 것 중 하나를 고르는 칸. */
    private static Field one(String path, String name, DefinitionStore<?> store, Function<String, String> label) {
        return Fields.choice(path, name, null, () -> labels(store, label));
    }

    private static Map<String, String> labels(DefinitionStore<?> store, Function<String, String> label) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String id : store.ids()) result.put(id, label.apply(id));
        return result;
    }

    private static String reference(Entry entry, String key, String what, DefinitionStore<?> store) {
        String id = entry.text(key);
        if (!store.exists(id)) throw new IllegalArgumentException("없는 " + what + "입니다: " + id);
        return id;
    }

    private static Condition condition(Predicate<Player> test, Function<Player, String> description) {
        return new Condition() {
            @Override
            public boolean test(Player player) {
                return test.test(player);
            }

            @Override
            public String describe(Player player) {
                return description.apply(player);
            }
        };
    }
}
