package org.rpg.rpgQuest.talk;

import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgQuest.codex.CodexService;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Npc;
import org.rpg.rpgQuest.content.Quest;
import org.rpg.rpgQuest.quest.QuestService;
import org.rpg.rpgQuest.story.PortalService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 인물에게 말을 걸었을 때 무슨 대화를 할지 정한다. */
public final class TalkService {

    /** 한 번 클릭한 것이 두 번 오거나, 마구 눌러서 대사를 놓치는 것을 막는다. */
    private static final long CLICK_INTERVAL = 200_000_000L;

    private final RpgCoreApi core;
    private final Content content;
    private final QuestService quests;
    private final CodexService codex;
    private final DialogService dialogs;
    private final PortalService portals;
    private final Map<UUID, Long> lastClick = new HashMap<>();

    public TalkService(RpgCoreApi core, Content content, QuestService quests, CodexService codex, DialogService dialogs, PortalService portals) {
        this.core = core;
        this.content = content;
        this.quests = quests;
        this.codex = codex;
        this.dialogs = dialogs;
        this.portals = portals;
    }

    public void quit(Player player) {
        lastClick.remove(player.getUniqueId());
        dialogs.forget(player);
    }

    /** 없는 인물이거나 이 유저에게 보이지 않아야 하는 인물이면 아무 일도 하지 않는다. */
    public void click(Player player, String npcId) {
        Npc npc = content.npcs().get(npcId);
        if (npc == null || player.isDead() || npc.visible() != null && !npc.visible().isMet(player)) return;
        long now = System.nanoTime();
        Long last = lastClick.put(player.getUniqueId(), now);
        if (last != null && now - last < CLICK_INTERVAL || dialogs.skip(player, npcId)) return;

        List<DialogService.Choice> topics = topics(player, npcId);
        // 줄 퀘스트가 있어도 이동할 수 있어야 한다
        if (npc.warp() != null && !topics.isEmpty()) topics.add(new DialogService.Choice("§b이동하기", () -> smallTalk(player, npc)));
        if (topics.isEmpty()) smallTalk(player, npc);
        else if (topics.size() == 1) topics.getFirst().action().run();
        else dialogs.ask(player, npcId, List.of(), topics);
    }

    private List<DialogService.Choice> topics(Player player, String npc) {
        List<DialogService.Choice> result = new ArrayList<>();
        for (Quest quest : quests.readyAt(player, npc)) result.add(new DialogService.Choice("§a완료: " + quest.name(), () -> finish(player, npc, quest)));
        quests.talksAt(player, npc).forEach((quest, talk) -> result.add(new DialogService.Choice("§e" + quest.name(), () -> dialogs.say(player, npc, talk.lines(), () -> {
            quests.talked(player, quest, talk);
            if (npc.equals(quest.turnIn()) && quests.isReady(player, quest)) finish(player, npc, quest);
            else met(player, npc);
        }))));
        for (Quest quest : quests.offersAt(player, npc)) {
            if (quests.hasLevel(player, quest)) result.add(new DialogService.Choice(quest.kind().color() + "새 퀘스트: " + quest.name(), () -> offer(player, npc, quest)));
        }
        return result;
    }

    private void offer(Player player, String npc, Quest quest) {
        List<String> lines = quest.offer().isEmpty() ? quest.description() : quest.offer();
        dialogs.ask(player, npc, lines, List.of(
                new DialogService.Choice("§a받기", () -> {
                    if (!quests.start(player, quest)) core.sendNotice(player, "§c[퀘스트] 지금은 받을 수 없습니다.");
                    met(player, npc);
                }),
                new DialogService.Choice("§7나중에", () -> met(player, npc))));
    }

    private void finish(Player player, String npc, Quest quest) {
        dialogs.say(player, npc, quest.complete(), () -> {
            if (!quests.finish(player, quest)) {
                core.sendNotice(player, "§c[퀘스트] 목표를 아직 채우지 못했습니다."); // 대화하는 사이에 아이템을 버렸다
                return;
            }
            // 이어지는 퀘스트가 있으면 다시 말을 걸지 않아도 된다
            for (Quest next : content.nextQuests(quest.id())) {
                if (!npc.equals(next.giver()) || !quests.canStart(player, next)) continue;
                offer(player, npc, next);
                return;
            }
            met(player, npc);
        });
    }

    private void smallTalk(Player player, Npc npc) {
        List<String> progress = quests.progressLinesAt(player, npc.id());
        if (!progress.isEmpty()) {
            dialogs.say(player, npc.id(), progress, () -> {
                met(player, npc.id());
                warp(player, npc);
            });
            return;
        }
        for (Npc.Talk talk : npc.talks()) {
            if (!talk.conditions().isMet(player)) continue;
            dialogs.say(player, npc.id(), talk.lines(), () -> {
                if (!talk.actions().rewards().isEmpty()) core.giveRewards(player, talk.actions(), npc.name());
                met(player, npc.id());
                tellNextLevel(player, npc.id());
                warp(player, npc);
            });
            return;
        }
        met(player, npc.id());
        tellNextLevel(player, npc.id());
        warp(player, npc);
    }

    private void warp(Player player, Npc npc) {
        if (npc.warp() != null) portals.warp(player, npc.warp());
    }

    private void tellNextLevel(Player player, String npc) {
        quests.offersAt(player, npc).stream().filter(quest -> !quests.hasLevel(player, quest)).mapToInt(Quest::level).min()
                .ifPresent(level -> core.sendNotice(player, "§7" + level + "레벨이 되면 새 퀘스트를 받을 수 있습니다."));
    }

    /** 대화가 끝난 뒤에 도감을 연다. 대사 사이에 도감 문구가 끼어들지 않게 하기 위해서다. */
    private void met(Player player, String npc) {
        codex.trigger(player, CodexEntry.Trigger.NPC, npc);
    }
}
