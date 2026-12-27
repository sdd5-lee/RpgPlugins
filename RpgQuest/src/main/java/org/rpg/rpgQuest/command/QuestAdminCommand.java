package org.rpg.rpgQuest.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.api.Ending;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Faction;
import org.rpg.rpgQuest.content.Quest;
import org.rpg.rpgQuest.content.RpgWorld;
import org.rpg.rpgQuest.player.Progress.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** /퀘스트관리. 인자 없이 쓰면 관리 창을 연다. */
public final class QuestAdminCommand implements TabExecutor {

    private static final String PREFIX = "§a[퀘스트] §f";
    private static final String NO_FACTION = "없음";
    private static final List<String> NPC_COMMANDS = List.of("인물", "워프", "명령어");

    /** 유저 한 명의 진행 상황을 바꾸는 명령어. */
    private interface PlayerAction {
        void run(Player target, String id);
    }

    /** @param ids 자동 완성에 보여 줄 이름. 이름을 받지 않는 명령어면 null */
    private record Sub(String usage, String help, Collection<String> ids, PlayerAction action) {
    }

    private final RpgQuest plugin;
    private final Content content;

    public QuestAdminCommand(RpgQuest plugin) {
        this.plugin = plugin;
        this.content = plugin.content();
    }

    /** 유저를 대상으로 하는 명령어. 이름은 그때그때의 설정에서 가져온다. */
    private Map<String, Sub> playerCommands(CommandSender sender) {
        Map<String, Sub> subs = new LinkedHashMap<>();
        subs.put("정보", new Sub("<유저>", "진행 상황, 불씨, 종족, 연 세계", null, (target, id) -> info(sender, target)));
        subs.put("시작", new Sub("<유저> <퀘스트>", "조건 없이 시작", content.quests().ids(), (target, id) -> plugin.quests().forceStart(target, find(content.quests(), id, "퀘스트"))));
        subs.put("완료", new Sub("<유저> <퀘스트>", "목표와 상관없이 끝냄", content.quests().ids(), (target, id) -> plugin.quests().forceFinish(target, find(content.quests(), id, "퀘스트"))));
        subs.put("지우기", new Sub("<유저> <퀘스트>", "진행과 끝낸 기록 지우기", content.quests().ids(), (target, id) -> {
            Quest quest = find(content.quests(), id, "퀘스트");
            plugin.quests().forget(target, other -> other.id().equals(quest.id()));
        }));
        List<String> bosses = content.entries().all().stream().filter(entry -> entry.trigger() == CodexEntry.Trigger.BOSS).map(CodexEntry::target).toList();
        subs.put("보스", new Sub("<유저> <보스>", "보스를 잡은 것으로 함", bosses, (target, id) -> {
            plugin.quests().bossKilled(target, id);
            plugin.codex().trigger(target, CodexEntry.Trigger.BOSS, id);
        }));
        subs.put("불씨", new Sub("<유저> <세계>", "불씨를 끈 것으로 함", content.emberWorlds().stream().map(RpgWorld::id).toList(), (target, id) -> {
            if (!plugin.story().extinguish(target, id)) throw new IllegalArgumentException("이미 끈 불씨입니다: " + id);
        }));
        subs.put("세계", new Sub("<유저> <세계>", "세계 열기", content.worlds().ids(), (target, id) -> plugin.story().openWorld(target, find(content.worlds(), id, "세계"))));
        subs.put("발견", new Sub("<유저> <장소>", "장소를 발견한 것으로 함", content.places().ids(),
                (target, id) -> plugin.story().discover(target, find(content.places(), id, "장소").id(), true)));
        List<String> factions = new ArrayList<>(content.factions().ids());
        factions.add(NO_FACTION);
        subs.put("종족", new Sub("<유저> <종족, 없음>", "종족 바꾸기", factions,
                (target, id) -> plugin.story().setFaction(target, id.equals(NO_FACTION) ? null : find(content.factions(), id, "종족"))));
        subs.put("결말", new Sub("<유저>", "마지막 보스를 쓰러뜨린 것으로 함", null, (target, id) -> {
            Ending ending = plugin.story().finishRagnarok(List.of(target));
            sender.sendMessage(PREFIX + (ending == Ending.HERO ? "결말 2: 세계를 구했습니다." : "결말 1: 시간이 되돌아갔습니다."));
        }));
        subs.put("대화", new Sub("<유저> <인물>", "NPC를 클릭한 것으로 함", content.npcs().ids(), (target, id) -> plugin.talks().click(target, id)));
        return subs;
    }

    private static <T> T find(DefinitionStore<T> store, String id, String what) {
        T found = store.get(id);
        if (found != null) return found;
        throw new IllegalArgumentException(store.exists(id) ? "잠긴 " + what + "입니다: " + store.problems().get(id) : "없는 " + what + "입니다: " + id);
    }

    // ==========================================
    // 실행
    // ==========================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            run(sender, args);
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c[퀘스트] " + e.getMessage());
        }
        return true;
    }

    private void run(CommandSender sender, String[] args) {
        if (args.length == 0) {
            plugin.editor().openHub(player(sender), null);
            return;
        }
        String rest = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).strip();
        switch (args[0]) {
            case "만들기" -> plugin.editor().createQuest(player(sender), required(rest, "만들기 <이름>"), null, null, null);
            case "수정" -> plugin.editor().openQuest(player(sender), idOf(content.quests(), required(rest, "수정 <퀘스트>"), content.names()::quest, "퀘스트"), null);
            case "인물" -> {
                if (rest.isEmpty()) plugin.editor().openNpcStand(player(sender), null);
                else plugin.editor().standNpc(player(sender), rest);
            }
            case "워프" -> plugin.editor().addWarp(player(sender), required(rest, "워프 <인물> [도착지 이름]"));
            case "명령어" -> plugin.editor().addCommand(player(sender), required(rest, "명령어 <인물> <명령어>"));
            case "확인" -> check(sender);
            case "다시읽기" -> sender.sendMessage(PREFIX + plugin.reload());
            default -> runFor(sender, args);
        }
    }

    private void runFor(CommandSender sender, String[] args) {
        Sub sub = playerCommands(sender).get(args[0]);
        if (sub == null) {
            help(sender);
            return;
        }
        String id = args.length > 2 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : null;
        if (args.length < 2 || sub.ids() != null && id == null) throw new IllegalArgumentException("사용법: /퀘스트관리 " + args[0] + " " + sub.usage());
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null || !plugin.players().isLoaded(target)) throw new IllegalArgumentException("접속 중인 유저가 아닙니다: " + args[1]);
        sub.action().run(target, id);
        // 대화는 다른 플러그인이 콘솔로 자주 쓸 수 있으므로 조용히 한다
        if (sub.ids() != null && !args[0].equals("대화")) sender.sendMessage(PREFIX + target.getName() + "에게 했습니다: " + args[0] + " " + id);
    }

    private static Player player(CommandSender sender) {
        if (sender instanceof Player player) return player;
        throw new IllegalArgumentException("게임 안에서만 쓸 수 있습니다.");
    }

    private static String required(String text, String usage) {
        if (text.isEmpty()) throw new IllegalArgumentException("사용법: /퀘스트관리 " + usage);
        return text;
    }

    /** 항목 이름이나 보이는 이름으로 찾는다. */
    private static String idOf(DefinitionStore<?> store, String text, Function<String, String> name, String what) {
        if (store.exists(text)) return text;
        return store.ids().stream().filter(id -> name.apply(id).equals(text)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("없는 " + what + "입니다: " + text));
    }

    private void help(CommandSender sender) {
        sender.sendMessage(PREFIX + "명령어");
        sender.sendMessage("§e/퀘스트관리 §7관리 창 열기");
        sender.sendMessage("§e/퀘스트관리 만들기 <이름> §7새 퀘스트");
        sender.sendMessage("§e/퀘스트관리 수정 <퀘스트> §7고치는 창 열기");
        sender.sendMessage("§e/퀘스트관리 인물 §7목록에서 골라 여기에 NPC 세우기");
        sender.sendMessage("§e/퀘스트관리 인물 <이름> §7여기에 NPC 세우거나 옮기기. 없는 인물이면 새로 만듭니다");
        sender.sendMessage("§e/퀘스트관리 워프 <인물> [도착지 이름] §7지금 서 있는 곳을 그 NPC의 이동 목록에 넣기");
        sender.sendMessage("§e/퀘스트관리 명령어 <인물> <명령어> §7그 NPC를 우클릭하면 콘솔이 실행할 명령어 넣기");
        playerCommands(sender).forEach((name, sub) -> sender.sendMessage("§e/퀘스트관리 " + name + " " + sub.usage() + " §7" + sub.help()));
        sender.sendMessage("§e/퀘스트관리 확인 §7빠진 것 찾기");
        sender.sendMessage("§e/퀘스트관리 다시읽기 §7파일을 직접 고쳤을 때");
    }

    private void check(CommandSender sender) {
        List<String> problems = content.findProblems(plugin.mobs().ids());
        sender.sendMessage(PREFIX + (problems.isEmpty() ? "빠진 것이 없습니다." : "확인할 것 " + problems.size() + "가지"));
        problems.forEach(problem -> sender.sendMessage("§7- " + problem));
    }

    private void info(CommandSender sender, Player target) {
        sender.sendMessage(PREFIX + target.getName() + "의 진행 상황");
        for (Quest quest : plugin.quests().active(target)) {
            sender.sendMessage("§e" + quest.name() + " §8" + quest.id());
            quest.objectives().forEach(objective -> sender.sendMessage("  §7- " + plugin.quests().goalText(target, quest, objective)));
        }
        var progress = plugin.players().get(target);
        Faction faction = plugin.story().faction(target);
        sender.sendMessage("§7끝낸 퀘스트: §f" + joined(progress.all(Log.DONE), content.names()::quest));
        sender.sendMessage("§7연 세계: §f" + joined(progress.all(Log.WORLDS), content.names()::world));
        sender.sendMessage("§7끈 불씨: §f" + joined(progress.all(Log.EMBERS), content.names()::world));
        sender.sendMessage("§7종족: §f" + (faction == null ? NO_FACTION : faction.name()) + " §7· 도감: §f" + plugin.codex().fillAll(target).opened()
                + "개 §7· 영구 행운: §f" + progress.luck());
    }

    private static String joined(Collection<String> ids, Function<String, String> name) {
        return ids.isEmpty() ? "없음" : ids.stream().map(name).collect(Collectors.joining(", "));
    }

    // ==========================================
    // 자동 완성
    // ==========================================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options(sender, args).stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(typed)).sorted().toList();
    }

    private Collection<String> options(CommandSender sender, String[] args) {
        Map<String, Sub> subs = playerCommands(sender);
        if (args.length == 1) {
            List<String> names = new ArrayList<>(List.of("만들기", "수정", "인물", "워프", "명령어", "확인", "다시읽기", "도움말"));
            names.addAll(subs.keySet());
            return names;
        }
        if (args.length == 2) {
            if (args[0].equals("수정")) return content.quests().ids();
            if (NPC_COMMANDS.contains(args[0])) return content.npcs().ids();
            return subs.containsKey(args[0]) ? Bukkit.getOnlinePlayers().stream().map(Player::getName).toList() : List.of();
        }
        Sub sub = args.length == 3 ? subs.get(args[0]) : null;
        return sub == null || sub.ids() == null ? List.of() : sub.ids();
    }
}
