package org.rpg.rpgQuest.quest;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Objective;
import org.rpg.rpgQuest.content.Quest;
import org.rpg.rpgQuest.player.Players;
import org.rpg.rpgQuest.player.Progress;
import org.rpg.rpgQuest.player.Progress.Log;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** 퀘스트를 받고, 목표를 세고, 끝낸다. */
public final class QuestService {

    private static final String PREFIX = "§e[퀘스트] §f";

    private final RpgCoreApi core;
    private final RpgStatApi stats;
    private final Content content;
    private final Players players;
    /** 목표를 모두 채웠다고 알린 퀘스트. 아이템을 버렸다가 다시 모으면 또 알린다. */
    private final Map<UUID, Set<String>> announced = new HashMap<>();

    public QuestService(RpgCoreApi core, RpgStatApi stats, Content content, Players players) {
        this.core = core;
        this.stats = stats;
        this.content = content;
        this.players = players;
    }

    // ==========================================
    // 접속
    // ==========================================

    /** 지난번에 저장하지 못해 받지 못한 보상을 다시 준다. */
    public void join(Player player) {
        for (String id : players.get(player).all(Log.DONE)) {
            Quest quest = content.quests().get(id);
            if (quest != null && !core.hasClaimed(player, quest.claimSource())) core.claimOnce(player, quest.claimSource(), quest.name(), quest.rewards());
        }
    }

    public void quit(Player player) {
        announced.remove(player.getUniqueId());
    }

    // ==========================================
    // 조회
    // ==========================================

    public boolean isDone(Player player, String quest) {
        return players.get(player).has(Log.DONE, quest);
    }

    public boolean isActive(Player player, String quest) {
        return players.get(player).isActive(quest);
    }

    /** 진행 중인 퀘스트. 메인이 먼저다. 관리자가 지웠거나 잠긴 것은 빠진다. */
    public List<Quest> active(Player player) {
        return sorted(players.get(player).active().stream().map(content.quests()::get).filter(quest -> quest != null).toList());
    }

    public List<Quest> done(Player player) {
        return sorted(players.get(player).all(Log.DONE).stream().map(content.quests()::get).filter(quest -> quest != null).toList());
    }

    /** 받을 수 있는 퀘스트. 레벨만 모자란 것도 들어 있다. */
    public List<Quest> open(Player player) {
        return sorted(content.quests().all().stream().filter(quest -> isOpen(player, quest)).toList());
    }

    private static List<Quest> sorted(List<Quest> quests) {
        return quests.stream().sorted(Comparator.comparing(Quest::kind).thenComparing(Quest::level)).toList();
    }

    private boolean isOpen(Player player, Quest quest) {
        Progress progress = players.get(player);
        return !progress.isActive(quest.id()) && !progress.has(Log.DONE, quest.id())
                && quest.after().stream().allMatch(previous -> progress.has(Log.DONE, previous)) && quest.conditions().isMet(player);
    }

    public boolean hasLevel(Player player, Quest quest) {
        return stats.getLevel(player) >= quest.level();
    }

    public boolean canStart(Player player, Quest quest) {
        return hasLevel(player, quest) && isOpen(player, quest);
    }

    /** 목표 하나에서 지금까지 센 수. 정한 수를 넘지 않는다. */
    public int count(Player player, Quest quest, Objective objective) {
        int count = objective instanceof Objective.Item item ? core.countItems(player, item.item())
                : players.get(player).count(quest.id(), objective.key());
        return Math.min(count, objective.amount());
    }

    public boolean isMet(Player player, Quest quest, Objective objective) {
        return count(player, quest, objective) >= objective.amount();
    }

    /** 진행 중이고 목표를 모두 채웠는지. */
    public boolean isReady(Player player, Quest quest) {
        return isActive(player, quest.id()) && quest.objectives().stream().allMatch(objective -> isMet(player, quest, objective));
    }

    /** 목표를 채운 뒤에 할 일. */
    public String howToFinish(Quest quest) {
        return switch (quest.finish()) {
            case NPC -> content.names().npc(quest.turnIn()) + "에게 돌아가세요.";
            case MENU -> "/퀘스트 창에서 완료하세요.";
            case AUTO -> "";
        };
    }

    // ==========================================
    // 받기와 끝내기
    // ==========================================

    /** 받을 수 없으면 false. */
    public boolean start(Player player, Quest quest) {
        if (!canStart(player, quest)) return false;
        forceStart(player, quest);
        return true;
    }

    /** 관리자가 조건 없이 시작한다. 끝낸 퀘스트면 다시 한다. */
    public void forceStart(Player player, Quest quest) {
        Progress progress = players.get(player);
        progress.remove(Log.DONE, quest.id());
        progress.start(quest.id());
        players.changed(player);
        forgetAnnounced(player, quest.id());
        player.sendMessage(PREFIX + "새 퀘스트: " + quest.kind().color() + quest.name());
        quest.objectives().forEach(objective -> player.sendMessage("  §7- " + goalText(player, quest, objective)));
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1, 1);
    }

    /** 끝낼 수 없으면 아무것도 하지 않고 false. */
    public boolean finish(Player player, Quest quest) {
        if (!isReady(player, quest)) return false;
        for (Objective objective : quest.objectives()) {
            if (objective instanceof Objective.Item item) core.takeItems(player, item.item(), item.amount());
        }
        forceFinish(player, quest);
        return true;
    }

    /** 관리자가 목표와 상관없이 끝낸다. */
    public void forceFinish(Player player, Quest quest) {
        Progress progress = players.get(player);
        progress.stop(quest.id());
        progress.add(Log.DONE, quest.id());
        forgetAnnounced(player, quest.id());
        player.sendMessage(PREFIX + "완료: " + quest.kind().color() + quest.name());
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
        if (core.hasClaimed(player, quest.claimSource())) {
            players.saveNow(player); // 시간을 되돌린 뒤 다시 끝낸 퀘스트다
            return;
        }
        quest.rewardTexts().forEach(text -> player.sendMessage("  §7+ §f" + text));
        // 끝낸 기록도 같은 파일에 함께 저장된다. 보상이 없어도 다른 모듈의 조건이 이 기록을 본다
        core.claimOnce(player, quest.claimSource(), quest.name(), quest.rewards());
    }

    /** 메인 퀘스트와, 포기해도 바로 다시 시작하는 퀘스트는 포기할 수 없다. */
    public boolean canAbandon(Quest quest) {
        return quest.kind() != Quest.Kind.MAIN && !quest.auto();
    }

    public boolean abandon(Player player, Quest quest) {
        if (!canAbandon(quest) || !isActive(player, quest.id())) return false;
        players.get(player).stop(quest.id());
        players.changed(player);
        forgetAnnounced(player, quest.id());
        player.sendMessage(PREFIX + "포기: " + quest.name());
        return true;
    }

    /** 진행과 끝낸 기록을 지운다. */
    public void forget(Player player, Predicate<Quest> which) {
        Progress progress = players.get(player);
        for (Quest quest : content.quests().all()) {
            if (!which.test(quest)) continue;
            progress.stop(quest.id());
            progress.remove(Log.DONE, quest.id());
            forgetAnnounced(player, quest.id());
        }
        players.changed(player);
    }

    // ==========================================
    // 목표 세기
    // ==========================================

    public void mobKilled(Player player, String mob, int level, boolean elite) {
        advance(player, objective -> objective instanceof Objective.Kill kill && kill.matches(mob, level, elite));
    }

    public void bossKilled(Player player, String boss) {
        advance(player, objective -> objective instanceof Objective.Boss wanted && wanted.boss().equals(boss));
    }

    public void visited(Player player, String place) {
        advance(player, objective -> objective instanceof Objective.Visit visit && visit.place().equals(place));
    }

    public void talked(Player player, Quest quest, Objective.Talk talk) {
        if (isActive(player, quest.id()) && !isMet(player, quest, talk)) addCount(player, quest, talk);
    }

    private void advance(Player player, Predicate<Objective> matches) {
        for (Quest quest : active(player)) {
            for (Objective objective : quest.objectives()) {
                if (matches.test(objective) && !isMet(player, quest, objective)) addCount(player, quest, objective);
            }
        }
    }

    private void addCount(Player player, Quest quest, Objective objective) {
        if (!isActive(player, quest.id())) return; // 앞의 목표를 채우면서 저절로 끝난 퀘스트다
        players.get(player).setCount(quest.id(), objective.key(), count(player, quest, objective) + 1);
        players.changed(player);
        String text = "§e" + quest.name() + " §7· " + goalText(player, quest, objective);
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacy(text));
        checkReady(player, quest);
    }

    /** "✔ 굶주린 늑대 처치 5/5" */
    public String goalText(Player player, Quest quest, Objective objective) {
        int count = count(player, quest, objective);
        boolean met = count >= objective.amount();
        return (met ? "§a✔ " : "§f") + content.names().objective(objective) + (objective.amount() > 1 ? " " + count + "/" + objective.amount() : "");
    }

    /** 1초마다 부른다. 조건과 아이템이 바뀐 것을 알려 주는 공통 이벤트가 없다. */
    public void tick(Player player) {
        for (Quest quest : active(player)) {
            for (Objective objective : quest.objectives()) {
                if (objective instanceof Objective.Check check && !isMet(player, quest, check) && check.condition().test(player)) addCount(player, quest, check);
            }
            checkReady(player, quest);
        }
        // 시작하면서 다른 퀘스트의 조건이 바뀔 수 있으므로 하나씩 다시 확인한다
        for (Quest quest : content.quests().all()) if (quest.auto()) start(player, quest);
    }

    private void checkReady(Player player, Quest quest) {
        Set<String> told = announced.computeIfAbsent(player.getUniqueId(), uuid -> new HashSet<>());
        if (!isReady(player, quest)) {
            told.remove(quest.id());
        } else if (quest.finish() == Quest.Finish.AUTO) {
            finish(player, quest);
        } else if (told.add(quest.id())) {
            player.sendMessage(PREFIX + "§e" + quest.name() + "§f의 목표를 모두 채웠습니다. " + howToFinish(quest));
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.4f);
        }
    }

    private void forgetAnnounced(Player player, String quest) {
        Set<String> told = announced.get(player.getUniqueId());
        if (told != null) told.remove(quest);
    }

    // ==========================================
    // 인물
    // ==========================================

    /** 이 인물에게 끝낼 수 있는 퀘스트. */
    public List<Quest> readyAt(Player player, String npc) {
        return active(player).stream().filter(quest -> npc.equals(quest.turnIn()) && isReady(player, quest)).toList();
    }

    /** 이 인물과 대화해야 하는 목표. */
    public Map<Quest, Objective.Talk> talksAt(Player player, String npc) {
        Map<Quest, Objective.Talk> result = new java.util.LinkedHashMap<>();
        for (Quest quest : active(player)) {
            for (Objective objective : quest.objectives()) {
                if (objective instanceof Objective.Talk talk && talk.npc().equals(npc) && !isMet(player, quest, talk)) result.put(quest, talk);
            }
        }
        return result;
    }

    /** 이 인물이 주는 퀘스트. 레벨만 모자란 것도 들어 있다. */
    public List<Quest> offersAt(Player player, String npc) {
        return open(player).stream().filter(quest -> npc.equals(quest.giver())).toList();
    }

    /** 이 인물이 주거나 끝내 주는, 아직 하는 중인 퀘스트의 대사. */
    public List<String> progressLinesAt(Player player, String npc) {
        List<String> result = new ArrayList<>();
        for (Quest quest : active(player)) {
            if (result.isEmpty() && (npc.equals(quest.giver()) || npc.equals(quest.turnIn()))) result.addAll(quest.progress());
        }
        return result;
    }
}
