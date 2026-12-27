package org.rpg.rpgQuest.story;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgQuest.api.Ending;
import org.rpg.rpgQuest.codex.CodexService;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.content.CodexGroup;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Faction;
import org.rpg.rpgQuest.content.Place;
import org.rpg.rpgQuest.content.Quest;
import org.rpg.rpgQuest.content.RpgWorld;
import org.rpg.rpgQuest.content.Settings;
import org.rpg.rpgQuest.content.Warp;
import org.rpg.rpgQuest.player.Players;
import org.rpg.rpgQuest.player.Progress;
import org.rpg.rpgQuest.player.Progress.Log;
import org.rpg.rpgQuest.quest.QuestService;
import org.rpg.rpgStat.api.DropStat;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 세계, 장소, 불씨, 종족, 결말. */
public final class StoryService {

    private static final String LUCK_SOURCE = "rpgquest:luck";
    private static final String BYPASS = "rpgquest.bypass";

    /** 세계 완성 조건 하나와 채웠는지. */
    public record Check(String text, boolean met) {
    }

    private final RpgCoreApi core;
    private final RpgStatApi stats;
    private final Content content;
    private final Players players;
    private final QuestService quests;
    private final CodexService codex;
    /** 지금 들어가 있는 장소. */
    private final Map<UUID, Set<String>> inside = new HashMap<>();

    public StoryService(RpgCoreApi core, RpgStatApi stats, Content content, Players players, QuestService quests, CodexService codex) {
        this.core = core;
        this.stats = stats;
        this.content = content;
        this.players = players;
        this.quests = quests;
        this.codex = codex;
    }

    public void join(Player player) {
        applyLuck(player);
        giveEmberRewards(player);
        checkCompletion(player);
    }

    public void quit(Player player) {
        inside.remove(player.getUniqueId());
        stats.removeSource(player, LUCK_SOURCE);
    }

    // ==========================================
    // 장소와 세계
    // ==========================================

    /** 1초마다 부른다. */
    public void tick(Player player) {
        Location location = player.getLocation();
        Set<String> before = inside.getOrDefault(player.getUniqueId(), Set.of());
        Set<String> now = new HashSet<>();
        for (Place place : content.places().all()) {
            if (place.at() == null || !place.at().contains(location)) continue;
            now.add(place.id());
            discover(player, place.id(), !before.contains(place.id()));
        }
        inside.put(player.getUniqueId(), now);

        RpgWorld world = content.worldAt(location);
        if (world != null && isOpen(player, world) && players.get(player).add(Log.VISITED, world.id())) {
            players.changed(player);
            checkCompletion(player);
        }
    }

    /** @param entered 방금 들어왔는지. 머무는 동안 퀘스트를 받아도 목표가 채워지도록 매번 부른다 */
    public void discover(Player player, String place, boolean entered) {
        if (players.get(player).add(Log.PLACES, place)) {
            players.changed(player);
            player.sendTitle("", "§f" + content.names().place(place) + " §7발견", 10, 50, 20);
        }
        if (entered) codex.trigger(player, CodexEntry.Trigger.PLACE, place);
        quests.visited(player, place);
    }

    public boolean isOpen(Player player, RpgWorld world) {
        return world.open() || players.get(player).has(Log.WORLDS, world.id());
    }

    /** 다른 방법으로 들어와도 되는지. 관리자는 열지 않은 세계에도 들어간다. */
    public boolean canEnter(Player player, RpgWorld world) {
        // 접속하는 중에 다른 플러그인이 옮기는 유저는 아직 진행 상황이 없다
        return world.open() || player.hasPermission(BYPASS) || players.isLoaded(player) && isOpen(player, world);
    }

    public void openWorld(Player player, RpgWorld world) {
        if (world.open() || !players.get(player).add(Log.WORLDS, world.id())) return;
        players.changed(player);
        player.sendMessage("§d[세계] §f" + world.name() + "(으)로 가는 길이 열렸습니다. 포털로 갈 수 있습니다.");
        player.sendTitle("§d" + world.name(), "§7새로운 세계가 열렸습니다", 10, 60, 20);
        player.playSound(player.getLocation(), Sound.BLOCK_END_PORTAL_SPAWN, 0.5f, 1.3f);
    }

    /** 갈 수 없는 이유. 갔으면 null. */
    public String travel(Player player, RpgWorld world) {
        if (!isOpen(player, world) && !player.hasPermission(BYPASS)) return "아직 갈 수 없는 세계입니다. 메인 퀘스트를 진행하면 열립니다.";
        if (!stats.canTravel(player)) return "보스전에서는 포털을 쓸 수 없습니다.";
        Location arrival = world.arrival() == null ? null : world.arrival().toLocation();
        if (arrival == null) return world.name() + "은(는) 아직 준비 중입니다.";
        if (!player.teleport(arrival)) return "지금은 이동할 수 없습니다.";
        showArrival(player, world);
        return null;
    }

    /** 인물이 보내 줄 수 없는 이유. 보낼 수 있으면 비어 있다. */
    public List<String> warpProblems(Player player, Warp warp) {
        if (warp.at().toLocation() == null) return List.of("아직 준비 중인 곳입니다.");
        RpgWorld world = content.worldAt(warp.at());
        if (world != null && !canEnter(player, world)) return List.of("아직 갈 수 없는 세계입니다. 메인 퀘스트를 진행하면 열립니다.");
        List<String> unmet = warp.conditions().unmet(player);
        if (!unmet.isEmpty()) return unmet.stream().map(condition -> "필요: " + condition).toList();
        if (core.isInCombat(player)) return List.of("전투 중에는 이동할 수 없습니다. (" + core.combatSecondsLeft(player) + "초)");
        return stats.canTravel(player) ? List.of() : List.of("보스전에서는 이동할 수 없습니다.");
    }

    /** 갈 수 없는 이유. 갔으면 비어 있다. */
    public List<String> warp(Player player, Warp warp) {
        List<String> problems = warpProblems(player, warp);
        if (!problems.isEmpty()) return problems;
        Location to = warp.at().toLocation();
        RpgWorld world = content.worldAt(to);
        RpgWorld from = content.worldAt(player.getLocation());
        if (!player.teleport(to)) return List.of("지금은 이동할 수 없습니다.");
        if (world != null && !world.equals(from)) showArrival(player, world);
        else player.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.4f, 1.2f);
        return List.of();
    }

    private static void showArrival(Player player, RpgWorld world) {
        player.sendTitle("§f" + world.name(), world.levels().isEmpty() ? "" : "§7" + world.levels() + "레벨", 10, 50, 20);
        player.playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, 0.3f, 1.4f);
    }

    // ==========================================
    // 세계 완성
    // ==========================================

    /** 세계 완성 조건. 고른 종족의 몬스터와 왕은 뺀다. */
    public List<Check> completion(Player player, RpgWorld world) {
        List<Check> result = new ArrayList<>();
        result.add(new Check(world.name() + "에 들어가기", players.get(player).has(Log.VISITED, world.id())));
        List<CodexEntry> entries = new ArrayList<>();
        for (CodexGroup group : content.groups().all()) {
            if (world.id().equals(group.world())) entries.addAll(content.entriesOf(group.id()));
        }
        Faction friend = faction(player);
        if (world.needMonsters()) {
            List<CodexEntry> monsters = entries.stream().filter(entry -> entry.kind() == CodexEntry.Kind.MONSTER && !entry.hidden()
                    && !isFriend(friend, entry)).toList();
            long opened = monsters.stream().filter(entry -> codex.isOpen(player, entry)).count();
            result.add(new Check("모든 몬스터 처치 " + opened + "/" + monsters.size(), !monsters.isEmpty() && opened == monsters.size()));
        }
        if (world.needBoss()) {
            result.add(new Check("보스 처치", entries.stream().anyMatch(entry -> entry.kind() == CodexEntry.Kind.BOSS && !entry.hidden()
                    && !isFriend(friend, entry) && codex.isOpen(player, entry))));
        }
        return result;
    }

    private static boolean isFriend(Faction faction, CodexEntry entry) {
        if (faction == null || entry.target() == null) return false;
        return faction.mobs().contains(entry.target()) || entry.target().equals(faction.boss());
    }

    public boolean isComplete(Player player, String world) {
        return core.hasClaimed(player, completeSource(world));
    }

    private static String completeSource(String world) {
        return "world:" + world + ":complete";
    }

    public void checkCompletion(Player player) {
        for (RpgWorld world : content.worlds().all()) {
            if (isComplete(player, world.id()) || !completion(player, world).stream().allMatch(Check::met)) continue;
            player.sendMessage("§d[세계] §f" + world.name() + "을(를) 완성했습니다.");
            player.sendTitle("§d" + world.name() + " 완성", "", 10, 60, 20);
            core.claimOnce(player, completeSource(world.id()), world.name() + " 완성", world.completeRewards());
        }
    }

    // ==========================================
    // 불씨
    // ==========================================

    public boolean extinguish(Player player, String worldId) {
        RpgWorld world = content.worlds().get(worldId);
        if (world == null || !world.ember()) throw new IllegalArgumentException("불씨가 없는 세계입니다: " + worldId);
        if (!players.get(player).add(Log.EMBERS, worldId)) return false;
        players.changed(player);
        player.sendMessage("§6[불씨] §f" + world.name() + "의 불씨를 껐습니다. §7(" + countEmbers(List.of(player)) + "/" + content.emberIds().size() + ")");
        player.playSound(player.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 1, 0.8f);
        giveEmberRewards(player);
        return true;
    }

    private void giveEmberRewards(Player player) {
        for (String world : players.get(player).all(Log.EMBERS)) {
            if (!core.hasClaimed(player, "ember:" + world)) {
                core.claimOnce(player, "ember:" + world, content.names().world(world) + "의 불씨", content.settings().emberRewards());
            }
        }
    }

    /** 여러 사람이 같은 불씨를 껐으면 한 번만 센다. */
    public int countEmbers(Collection<? extends Player> party) {
        Set<String> kinds = new HashSet<>();
        for (Player player : party) kinds.addAll(players.get(player).all(Log.EMBERS));
        kinds.retainAll(content.emberIds());
        return kinds.size();
    }

    // ==========================================
    // 종족
    // ==========================================

    /** 고르지 않았거나 설정에서 지운 종족이면 null. */
    public Faction faction(Player player) {
        String id = players.get(player).faction();
        return id == null ? null : content.factions().get(id);
    }

    /** 이미 골랐으면 false. */
    public boolean chooseFaction(Player player, Faction faction) {
        if (faction(player) != null) return false;
        setFaction(player, faction);
        player.sendMessage("§d[세계] §f이제 " + faction.name() + "의 편입니다.");
        return true;
    }

    public void setFaction(Player player, Faction faction) {
        players.get(player).setFaction(faction == null ? null : faction.id());
        players.saveNow(player);
        checkCompletion(player);
    }

    // ==========================================
    // 결말
    // ==========================================

    public Ending finishRagnarok(Collection<? extends Player> party) {
        Ending ending = countEmbers(party) >= content.emberIds().size() ? Ending.HERO : Ending.REBIRTH;
        for (Player player : List.copyOf(party)) end(player, ending);
        return ending;
    }

    private void end(Player player, Ending ending) {
        Settings.EndingText text = content.settings().endings().get(ending);
        Progress progress = players.get(player);
        progress.add(Log.ENDINGS, ending.id());
        if (ending == Ending.REBIRTH) {
            quests.forget(player, quest -> quest.kind() == Quest.Kind.MAIN);
            progress.clear(Log.EMBERS);
            progress.setFaction(null);
        }
        player.sendTitle(text.title(), "", 20, 100, 40);
        text.lines().forEach(player::sendMessage);
        String source = "ending:" + ending.id();
        if (core.hasClaimed(player, source)) players.saveNow(player);
        else core.claimOnce(player, source, "결말", text.rewards());
    }

    // ==========================================
    // 영구 행운
    // ==========================================

    public void addLuck(Player player, String source, int amount) {
        players.get(player).addLuck(source, amount);
        players.saveNow(player); // 받은 기록은 이미 저장됐으므로 행운도 바로 저장한다
        applyLuck(player);
    }

    private void applyLuck(Player player) {
        int luck = players.get(player).luck();
        if (luck == 0) stats.removeSource(player, LUCK_SOURCE);
        else stats.setSource(player, LUCK_SOURCE, List.of(StatModifier.flat(DropStat.LUCK, luck)));
    }
}
