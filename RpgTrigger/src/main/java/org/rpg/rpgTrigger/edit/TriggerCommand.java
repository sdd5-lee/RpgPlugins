package org.rpg.rpgTrigger.edit;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgTrigger.RpgTrigger;
import org.rpg.rpgTrigger.content.Actions;
import org.rpg.rpgTrigger.content.Kind;
import org.rpg.rpgTrigger.content.Trigger;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/** 관리자가 쓰는 /트리거. 유저가 쓰는 트리거 명령어는 {@link org.rpg.rpgTrigger.run.CustomCommand}가 받는다. */
public final class TriggerCommand implements TabExecutor {

    /** 명령어로 바로 넣을 수 있는 할 일. 나머지는 창에서 넣는다. */
    private enum Quick {
        CONSOLE("콘솔", Actions.CONSOLE, "command"),
        PLAYER("유저", Actions.PLAYER, "command"),
        MESSAGE("문구", Actions.MESSAGE, "text");

        private final String label;
        private final String type;
        private final String key;

        Quick(String label, String type, String key) {
            this.label = label;
            this.type = type;
            this.key = key;
        }
    }

    private static final String EDIT = "수정";
    private static final String RUN = "실행";
    private static final String WAND = "완드";
    private static final List<String> HELP = List.of(
            "§e[트리거] §7이름은 마음대로 정합니다. 같은 이름에 다시 쓰면 할 일이 차례로 더해집니다.",
            "§f/트리거 §7창 열기",
            "§f/트리거 명령어 <이름> <콘솔|유저|문구> <내용> §7새 명령어",
            "§f/트리거 클릭 <이름> <콘솔|유저|문구> <내용> §7바라보는 블록을 누르면",
            "§f/트리거 구역 <이름> <콘솔|유저|문구> <내용> §7완드로 고른 구역에 들어가면",
            "§f/트리거 클릭 <이름> §7바라보는 블록 더하기",
            "§f/트리거 구역 <이름> §7완드로 고른 구역으로 바꾸기",
            "§f/트리거 완드 §7구역의 두 모서리를 고르는 완드",
            "§f/트리거 수정 <명령어|클릭|구역> <이름> §7고치는 창",
            "§f/트리거 실행 <명령어|클릭|구역> <이름> <유저> [값] §7조건을 보지 않고 해 보기",
            "§8콘솔: 관리자 권한으로 실행 · 유저: 유저가 친 것처럼 실행 · 문구: 채팅 안내",
            "§8예: /트리거 명령어 회복 콘솔 스탯관리 회복 {player}");

    private final RpgTrigger plugin;

    public TriggerCommand(RpgTrigger plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (plugin.editor() == null) {
            sender.sendMessage("§c[트리거] 서버가 아직 켜지는 중입니다.");
            return true;
        }
        try {
            run(sender, args);
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c[트리거] " + e.getMessage());
        }
        return true;
    }

    private void run(CommandSender sender, String[] args) {
        String first = args.length == 0 ? "" : args[0];
        Kind kind = Kind.find(first);
        if (args.length == 0) {
            plugin.core().openSettings(player(sender), plugin.getName());
        } else if (kind != null) {
            make(player(sender), kind, args);
        } else if (first.equals(WAND)) {
            plugin.editor().giveWand(player(sender));
        } else if (first.equals(EDIT) && args.length == 3) {
            plugin.editor().open(player(sender), kind(args[1]), args[2]);
        } else if (first.equals(RUN) && args.length >= 4) {
            force(sender, args);
        } else {
            HELP.forEach(sender::sendMessage);
        }
    }

    private void make(Player player, Kind kind, String[] args) {
        if (args.length == 2 && kind != Kind.COMMAND) {
            plugin.editor().move(player, kind, args[1]);
            return;
        }
        if (args.length < 4) throw new IllegalArgumentException("사용법: /트리거 " + kind.label() + " <이름> <콘솔|유저|문구> <내용>");
        Quick quick = Arrays.stream(Quick.values()).filter(each -> each.label.equals(args[2])).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("이름 뒤에는 콘솔, 유저, 문구 중 하나를 적습니다: " + args[2]));
        plugin.editor().addAction(player, kind, args[1], quick.type, quick.key, String.join(" ", Arrays.copyOfRange(args, 3, args.length)));
    }

    private void force(CommandSender sender, String[] args) {
        Kind kind = kind(args[1]);
        Trigger trigger = plugin.triggers().find(kind, args[2]);
        if (trigger == null) throw new IllegalArgumentException("없는 " + kind.label() + " 트리거입니다: " + args[2]);
        Player target = Bukkit.getPlayerExact(args[3]);
        if (target == null) throw new IllegalArgumentException("접속하지 않은 유저입니다: " + args[3]);
        plugin.runner().force(target, trigger, List.of(args).subList(4, args.length));
        sender.sendMessage("§a[트리거] " + target.getName() + "에게 실행했습니다.");
    }

    private static Kind kind(String label) {
        Kind kind = Kind.find(label);
        if (kind == null) throw new IllegalArgumentException("명령어, 클릭, 구역 중 하나를 적습니다: " + label);
        return kind;
    }

    private static Player player(CommandSender sender) {
        if (sender instanceof Player player) return player;
        throw new IllegalArgumentException("게임 안에서만 쓸 수 있습니다.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (plugin.editor() == null) return List.of();
        String typed = args[args.length - 1];
        return suggest(args).filter(word -> word.startsWith(typed)).toList();
    }

    private Stream<String> suggest(String[] args) {
        Stream<String> kinds = Arrays.stream(Kind.values()).map(Kind::label);
        if (args.length == 1) return Stream.concat(kinds, Stream.of(WAND, EDIT, RUN, "도움말"));
        Kind kind = Kind.find(args[0]);
        if (kind != null) {
            return switch (args.length) {
                case 2 -> plugin.editor().ids(kind).stream();
                case 3 -> Arrays.stream(Quick.values()).map(quick -> quick.label);
                default -> Stream.of("{player}", "{1}", "{all}").filter(word -> kind == Kind.COMMAND || word.equals("{player}"));
            };
        }
        if (!args[0].equals(EDIT) && !args[0].equals(RUN)) return Stream.of();
        if (args.length == 2) return kinds;
        Kind target = Kind.find(args[1]);
        if (args.length == 3) return target == null ? Stream.of() : plugin.editor().ids(target).stream();
        return args.length == 4 && args[0].equals(RUN) ? Bukkit.getOnlinePlayers().stream().map(Player::getName) : Stream.of();
    }
}
