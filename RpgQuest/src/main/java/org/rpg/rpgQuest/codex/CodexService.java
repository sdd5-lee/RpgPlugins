package org.rpg.rpgQuest.codex;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.content.CodexGroup;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Stage;
import org.rpg.rpgQuest.player.Players;
import org.rpg.rpgQuest.player.Progress;
import org.rpg.rpgQuest.player.Progress.Log;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** 도감 항목을 열고, 채운 만큼 보상을 준다. */
public final class CodexService {

    /** 채운 정도. 숨은 항목은 세지 않는다. */
    public record Fill(int opened, int total) {
        public int percent() {
            return total == 0 ? 0 : (int) (opened * 100L / total);
        }
    }

    private final RpgCoreApi core;
    private final Content content;
    private final Players players;
    /** 항목이 열린 뒤에 할 일. 세계 완성을 확인한다. */
    private Consumer<Player> onOpen = player -> { };

    public CodexService(RpgCoreApi core, Content content, Players players) {
        this.core = core;
        this.content = content;
        this.players = players;
    }

    public void setOnOpen(Consumer<Player> onOpen) {
        this.onOpen = onOpen;
    }

    // ==========================================
    // 조회
    // ==========================================

    public boolean isOpen(Player player, CodexEntry entry) {
        return players.get(player).has(Log.CODEX, entry.id());
    }

    public boolean hasClue(Player player, CodexEntry entry) {
        return entry.clue() != null && (isOpen(player, entry) || players.get(player).has(Log.CLUES, entry.id()));
    }

    /** 숨은 항목은 단서나 항목을 연 뒤에만 보인다. */
    public boolean isListed(Player player, CodexEntry entry) {
        return !entry.hidden() || isOpen(player, entry) || hasClue(player, entry);
    }

    public Fill fill(Player player, CodexGroup group) {
        return count(player, content.entriesOf(group.id()));
    }

    public Fill fillAll(Player player) {
        return count(player, content.entries().all());
    }

    private Fill count(Player player, Collection<CodexEntry> entries) {
        List<CodexEntry> counted = entries.stream().filter(entry -> !entry.hidden()).toList();
        return new Fill((int) counted.stream().filter(entry -> isOpen(player, entry)).count(), counted.size());
    }

    public boolean hasReward(Player player, CodexGroup group, Stage stage) {
        return core.hasClaimed(player, source(group, stage));
    }

    public boolean hasReward(Player player, Stage stage) {
        return core.hasClaimed(player, allSource(stage));
    }

    // ==========================================
    // 열기
    // ==========================================

    /** 그 일로 열리는 항목을 모두 연다. */
    public void trigger(Player player, CodexEntry.Trigger trigger, String target) {
        for (CodexEntry entry : content.entries().all()) {
            if (entry.trigger() == trigger && target.equals(entry.target()) && entry.conditions().isMet(player)) open(player, entry);
        }
        if (trigger != CodexEntry.Trigger.PLACE) return;
        for (CodexEntry entry : content.entries().all()) if (target.equals(entry.cluePlace())) openClue(player, entry);
    }

    /** 1초마다 부른다. 조건만으로 열리는 항목을 확인한다. */
    public void tick(Player player) {
        for (CodexEntry entry : content.entries().all()) {
            if (entry.trigger() == CodexEntry.Trigger.CONDITION && !isOpen(player, entry) && entry.conditions().isMet(player)) open(player, entry);
        }
    }

    /** 이미 열었으면 아무것도 하지 않는다. */
    public void open(Player player, CodexEntry entry) {
        if (!players.get(player).add(Log.CODEX, entry.id())) return;
        players.changed(player);
        player.sendMessage("§b[도감] §f새 항목: §e" + entry.name() + " §7/신화도감");
        if (content.settings().codexText()) entry.text().forEach(line -> player.sendMessage("  §7" + line));
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1, 1.2f);
        giveRewards(player);
        onOpen.accept(player);
    }

    private void openClue(Player player, CodexEntry entry) {
        if (entry.clue() == null || isOpen(player, entry) || !players.get(player).add(Log.CLUES, entry.id())) return;
        players.changed(player);
        player.sendMessage("§b[도감] §f" + entry.name() + "의 단서: §e" + entry.clue());
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1, 0.8f);
    }

    // ==========================================
    // 보상
    // ==========================================

    private static String source(CodexGroup group, Stage stage) {
        return "codex:" + group.id() + ":" + stage.percent();
    }

    private static String allSource(Stage stage) {
        return "codex:all:" + stage.percent();
    }

    /** 채운 단계 중 아직 받지 않은 보상을 모두 준다. 접속할 때와 항목이 열릴 때 부른다. */
    public void giveRewards(Player player) {
        for (CodexGroup group : content.groups().all()) {
            if (group.stages().isEmpty()) continue;
            Fill fill = fill(player, group);
            for (Stage stage : group.stages()) give(player, stage, fill, source(group, stage), group.name() + " 도감 " + stage.percent() + "%");
        }
        Fill all = fillAll(player);
        for (Stage stage : content.settings().codexStages()) give(player, stage, all, allSource(stage), "신화 도감 " + stage.percent() + "%");
    }

    private void give(Player player, Stage stage, Fill fill, String source, String origin) {
        if (!stage.isReached(fill.opened(), fill.total()) || core.hasClaimed(player, source)) return;
        player.sendMessage("§b[도감] §f" + origin + "를 채웠습니다. §e" + String.join(", ", stage.rewardTexts()));
        core.claimOnce(player, source, origin, stage.rewards());
    }
}
