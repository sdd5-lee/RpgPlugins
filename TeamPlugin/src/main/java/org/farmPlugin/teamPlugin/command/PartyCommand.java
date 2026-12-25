package org.farmPlugin.teamPlugin.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.PartyActions;
import org.farmPlugin.teamPlugin.PartyMessages;
import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.api.PartyView;
import org.farmPlugin.teamPlugin.finder.FinderMenus;
import org.farmPlugin.teamPlugin.party.Listing;
import org.farmPlugin.teamPlugin.party.PartyException;
import org.farmPlugin.teamPlugin.party.PartyService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/** /파티. 창에서 하는 일도 모두 명령어로 할 수 있다. */
public final class PartyCommand implements TabExecutor {

    private static final String ADMIN = "teamplugin.admin";
    private static final List<String> SUBCOMMANDS = List.of("생성", "초대", "수락", "거절", "나가기", "추방", "위임", "해체",
            "찾기", "모집", "신청", "도움말");
    private static final List<String> ADMIN_SUBCOMMANDS = List.of("설정", "목록", "해체", "넣기", "소환");

    private final PartyService service;
    private final PartyActions actions;
    private final FinderMenus finder;
    private final Consumer<Player> settings;

    /** @param settings 설정 창을 여는 일 */
    public PartyCommand(PartyService service, PartyActions actions, FinderMenus finder, Consumer<Player> settings) {
        this.service = service;
        this.actions = actions;
        this.finder = finder;
        this.settings = settings;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            if (args.length > 0 && args[0].equals("관리") && sender.hasPermission(ADMIN)) {
                admin(sender, args);
            } else if (sender instanceof Player player) {
                run(player, args);
            } else {
                sender.sendMessage("플레이어만 사용할 수 있습니다.");
            }
        } catch (PartyException e) {
            PartyMessages.error(sender, e.getMessage());
        }
        return true;
    }

    private void run(Player player, String[] args) throws PartyException {
        UUID uuid = player.getUniqueId();
        switch (args.length == 0 ? "" : args[0]) {
            case "" -> showParty(player);
            case "생성" -> service.create(uuid, player.getName());
            case "나가기" -> service.leave(uuid);
            case "해체" -> service.disband(uuid);
            case "초대" -> actions.invite(player, online(argument(args, 1, "/파티 초대 <유저>")));
            case "수락" -> service.accept(uuid, player.getName(), argument(args, 1, "/파티 수락 <유저>"));
            case "거절" -> actions.deny(player, argument(args, 1, "/파티 거절 <유저>"));
            case "추방" -> service.kick(uuid, argument(args, 1, "/파티 추방 <유저>"));
            case "위임" -> service.transfer(uuid, argument(args, 1, "/파티 위임 <유저>"));
            case "찾기" -> finder.openList(player);
            case "모집" -> recruit(player, args);
            case "신청" -> actions.apply(player, argument(args, 1, "/파티 신청 <파티장>"));
            default -> showHelp(player);
        }
    }

    private void recruit(Player player, String[] args) throws PartyException {
        String usage = "/파티 모집 <목적> <인원> [한마디]";
        if (argument(args, 1, usage).equals("취소")) {
            actions.cancelRecruit(player);
            return;
        }
        int wanted;
        try {
            wanted = Integer.parseInt(argument(args, 2, usage));
        } catch (NumberFormatException e) {
            throw new PartyException("인원은 숫자로 적어 주세요. 사용법: " + usage);
        }
        actions.recruit(player, args[1], wanted, String.join(" ", Arrays.copyOfRange(args, 3, args.length)));
    }

    private void admin(CommandSender sender, String[] args) throws PartyException {
        switch (args.length < 2 ? "" : args[1]) {
            case "설정" -> {
                if (!(sender instanceof Player player)) throw new PartyException("플레이어만 사용할 수 있습니다.");
                settings.accept(player);
            }
            case "목록" -> {
                List<PartyView> parties = service.allParties();
                PartyMessages.info(sender, "파티 " + parties.size() + "개");
                for (PartyView party : parties) {
                    String names = String.join(", ", party.members().stream().map(service::nameOf).toList());
                    sender.sendMessage("§7- §f" + names + (party.isLocked() ? " §c(" + party.lockReason() + ")" : ""));
                }
            }
            case "해체" -> {
                service.forceDisband(online(argument(args, 2, "/파티 관리 해체 <유저>")).getUniqueId());
                PartyMessages.info(sender, "파티를 해체했습니다.");
            }
            case "넣기" -> {
                String usage = "/파티 관리 넣기 <유저> <파티원>";
                Player target = online(argument(args, 2, usage));
                Player member = online(argument(args, 3, usage));
                service.forceJoin(target.getUniqueId(), target.getName(), member.getUniqueId());
                PartyMessages.info(sender, target.getName() + "님을 " + member.getName() + "님의 파티에 넣었습니다.");
            }
            case "소환" -> summon(sender, online(argument(args, 2, "/파티 관리 소환 <유저>")));
            default -> throw new PartyException("사용법: /파티 관리 <설정|목록|해체|넣기|소환>");
        }
    }

    private void summon(CommandSender sender, Player target) throws PartyException {
        if (!(sender instanceof Player admin)) throw new PartyException("플레이어만 사용할 수 있습니다.");
        PartyView party = service.partyOf(target.getUniqueId()).orElseThrow(() -> new PartyException("그 유저는 파티가 없습니다."));
        int count = 0;
        for (UUID uuid : party.members()) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || member.equals(admin) || !member.teleport(admin.getLocation())) continue;
            PartyMessages.info(member, "운영자가 불렀습니다.");
            count++;
        }
        PartyMessages.info(admin, count + "명을 불렀습니다.");
    }

    private void showParty(Player player) {
        PartyView party = service.partyOf(player.getUniqueId()).orElse(null);
        if (party == null) {
            PartyMessages.info(player, "파티가 없습니다. /파티 초대 <유저> 또는 /파티 찾기");
            return;
        }
        PartyMessages.info(player, "내 파티 (" + party.size() + "/" + service.settings().maxSize() + ")");
        for (UUID member : party.members()) {
            player.sendMessage((party.isLeader(member) ? "§6★ §f" : "§7- §f") + service.nameOf(member)
                    + (party.online().contains(member) ? "" : " §8접속 끊김"));
        }
    }

    private void showHelp(Player player) {
        PartyMessages.info(player, "명령어");
        player.sendMessage("§e/파티 §7내 파티 보기");
        player.sendMessage("§e/파티 초대 <유저> §7초대하기. 파티가 없으면 만들어집니다");
        player.sendMessage("§e/파티 수락, 거절 <유저> §7받은 초대나 신청에 답하기");
        player.sendMessage("§e/파티 나가기 §7파티에서 나가기");
        player.sendMessage("§e/파티 찾기 §7모집 중인 파티 보기");
        player.sendMessage("§e/파티 모집 <목적> <인원> [한마디] §7(파티장) 모집 올리기. 내리려면 /파티 모집 취소");
        player.sendMessage("§e/파티 추방, 위임 <유저> §7(파티장) 내보내기, 파티장 넘기기");
        player.sendMessage("§e/파티 해체 §7(파티장) 파티 없애기");
        player.sendMessage("§e/파티채팅 <할 말> §7파티원에게만 말하기. 줄여서 /ㅍ");
        if (player.hasPermission(ADMIN)) player.sendMessage("§c/파티 관리 <설정|목록|해체|넣기|소환>");
    }

    private static String argument(String[] args, int index, String usage) throws PartyException {
        if (args.length <= index) throw new PartyException("사용법: " + usage);
        return args[index];
    }

    private static Player online(String name) throws PartyException {
        Player player = Bukkit.getPlayerExact(name);
        if (player == null) throw new PartyException("접속 중인 유저가 아닙니다: " + name);
        return player;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        boolean admin = sender.hasPermission(ADMIN);
        if (args.length == 1) {
            List<String> options = new ArrayList<>(SUBCOMMANDS);
            if (admin) options.add("관리");
            return match(args[0], options);
        }
        if (args[0].equals("관리")) {
            if (!admin) return List.of();
            if (args.length == 2) return match(args[1], ADMIN_SUBCOMMANDS);
            return args.length == 3 || args.length == 4 && args[1].equals("넣기") ? null : List.of();
        }
        if (args.length == 3 && args[0].equals("모집")) {
            return match(args[2], IntStream.rangeClosed(2, service.settings().maxSize()).mapToObj(String::valueOf).toList());
        }
        if (args.length != 2) return List.of();
        return switch (args[0]) {
            case "초대", "수락", "거절" -> null; // 접속 중인 유저 이름
            case "추방", "위임" -> match(args[1], sender instanceof Player player ? memberNames(player) : List.of());
            case "신청" -> match(args[1], service.listings().stream().map(Listing::leaderName).toList());
            case "모집" -> {
                List<String> options = new ArrayList<>(service.targets().stream().map(FinderTarget::commandName).toList());
                options.add("취소");
                yield match(args[1], options);
            }
            default -> List.of();
        };
    }

    private List<String> memberNames(Player player) {
        return service.partyOf(player.getUniqueId())
                .map(party -> party.members().stream().map(service::nameOf).toList()).orElse(List.of());
    }

    private static List<String> match(String typed, Collection<String> options) {
        return options.stream().filter(option -> option.toLowerCase().startsWith(typed.toLowerCase())).toList();
    }
}
