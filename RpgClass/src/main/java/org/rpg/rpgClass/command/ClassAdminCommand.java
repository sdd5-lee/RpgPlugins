package org.rpg.rpgClass.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgClass.core.ClassDefinition;
import org.rpg.rpgClass.core.ClassService;
import org.rpg.rpgClass.core.StageRule;
import org.rpg.rpgClass.item.Ticket;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** /직업관리 */
public final class ClassAdminCommand implements TabExecutor {

    private static final List<String> ACTIONS = List.of("정보", "직업", "단계", "변경권", "무기권", "설정", "다시읽기");
    private static final String NONE = "없음";

    private final ClassService service;
    private final Supplier<String> reload;
    private final Consumer<Player> settings;

    /**
     * @param reload   설정을 다시 읽고 결과 문구를 돌려준다
     * @param settings 설정 창을 연다
     */
    public ClassAdminCommand(ClassService service, Supplier<String> reload, Consumer<Player> settings) {
        this.service = service;
        this.reload = reload;
        this.settings = settings;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "" : args[0];
        if (action.equals("다시읽기")) {
            sender.sendMessage("§e[직업] §f" + reload.get());
            return true;
        }
        if (action.equals("설정")) {
            if (sender instanceof Player player) settings.accept(player);
            else sender.sendMessage("§c게임 안에서만 쓸 수 있습니다.");
            return true;
        }
        if (!ACTIONS.contains(action)) {
            help(sender);
            return true;
        }
        Player player = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
        // 운영자가 뽑아 들고 다니며 나눠 줄 수 있게, 이름을 적지 않으면 자기가 받는다
        if (args.length == 1 && action.equals("무기권") && sender instanceof Player self) player = self;
        if (player == null || !service.isLoaded(player)) {
            sender.sendMessage("§c[직업] 접속 중인 유저를 적어 주세요.");
            return true;
        }
        String value = args.length > 2 ? args[2] : "";
        sender.sendMessage("§e[직업] §f" + switch (action) {
            case "정보" -> info(player);
            case "직업" -> setClass(player, value);
            case "단계" -> setStage(player, value);
            case "변경권" -> giveTicket(player, Ticket.CHANGE, value);
            case "무기권" -> giveTicket(player, Ticket.WEAPON, value);
            default -> throw new IllegalStateException(action);
        });
        return true;
    }

    private static void help(CommandSender sender) {
        sender.sendMessage("§e[직업 관리]");
        sender.sendMessage("§f/직업관리 정보 <유저>");
        sender.sendMessage("§f/직업관리 직업 <유저> <직업, 없음> §7- 조건 없이 바꿉니다. 없음은 단계까지 지웁니다.");
        sender.sendMessage("§f/직업관리 단계 <유저> <단계> §7- 조건 없이 정합니다.");
        sender.sendMessage("§f/직업관리 변경권 <유저> [개수]");
        sender.sendMessage("§f/직업관리 무기권 [유저] [개수] §7- 우클릭하면 직업 무기를 받는 이용권. 유저를 안 적으면 내가 받습니다.");
        sender.sendMessage("§f/직업관리 설정 §7- 직업, 전직 단계, 마을 구역을 고칩니다.");
        sender.sendMessage("§f/직업관리 다시읽기");
    }

    private String info(Player player) {
        ClassDefinition definition = service.definition(player);
        if (definition == null) return player.getName() + ": 직업 없음";
        StringBuilder text = new StringBuilder(player.getName() + ": " + definition.name() + " " + service.getStage(player) + "차 " + service.getTitle(player));
        StageRule next = service.nextStage(player);
        if (next == null) return text.append("\n§7마지막 단계입니다.").toString();
        text.append("\n§7").append(next.stage()).append("차 전직 조건");
        service.checks(player, next).forEach(check -> text.append(check.met() ? "\n§a✔ " : "\n§c✘ ").append("§f").append(check.text()));
        return text.toString();
    }

    private String setClass(Player player, String name) {
        ClassDefinition target = service.config().find(name);
        if (target == null && !name.equals(NONE)) return "직업을 찾을 수 없습니다: " + name;
        service.force(player, target);
        return player.getName() + "의 직업: " + (target == null ? NONE : target.name());
    }

    private String setStage(Player player, String text) {
        if (service.definition(player) == null) return "먼저 직업을 정해 주세요.";
        int stage = integer(text);
        if (stage < 1 || stage > service.config().maxStage()) return "단계는 1부터 " + service.config().maxStage() + "까지입니다.";
        String problem = service.setStage(player, stage);
        return problem != null ? problem : player.getName() + "의 단계: " + stage + "차 " + service.getTitle(player);
    }

    private String giveTicket(Player player, Ticket ticket, String text) {
        int amount = text.isEmpty() ? 1 : integer(text);
        if (amount < 1 || amount > 64) return "개수는 1부터 64까지입니다.";
        service.core().giveItems(player, service.core().createItems(ticket.itemId(), amount), ticket.displayName());
        return player.getName() + "에게 " + ticket.displayName() + " " + amount + "장을 주었습니다.";
    }

    /** 숫자가 아니면 -1. */
    private static int integer(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String action = args[0];
        Stream<String> options = switch (args.length) {
            case 1 -> ACTIONS.stream();
            case 2 -> action.equals("다시읽기") || action.equals("설정") ? Stream.<String>empty() : Bukkit.getOnlinePlayers().stream().map(Player::getName);
            case 3 -> switch (action) {
                case "직업" -> Stream.concat(service.config().classes().stream().map(ClassDefinition::name), Stream.of(NONE));
                case "단계" -> IntStream.rangeClosed(1, service.config().maxStage()).mapToObj(String::valueOf);
                default -> Stream.<String>empty();
            };
            default -> Stream.<String>empty();
        };
        return options.filter(option -> option.startsWith(args[args.length - 1])).toList();
    }
}
