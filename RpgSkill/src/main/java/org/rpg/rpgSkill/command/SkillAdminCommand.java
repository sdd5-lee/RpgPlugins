package org.rpg.rpgSkill.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillDefinition;
import org.rpg.rpgSkill.skill.SkillRegistry;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** /스킬관리 */
public final class SkillAdminCommand implements TabExecutor {

    private static final List<String> ACTIONS = List.of("목록", "정보", "지급", "회수", "레벨", "초기화", "재사용", "시전", "책", "설정", "다시읽기");
    private static final List<String> NEEDS_SKILL = List.of("지급", "회수", "레벨", "시전", "책");
    private static final int LIST_LIMIT = 30;

    private final SkillService service;
    private final Supplier<String> reload;
    private final Consumer<Player> settings;

    /**
     * @param reload   설정을 다시 읽고 결과 문구를 돌려준다
     * @param settings 설정 창을 연다
     */
    public SkillAdminCommand(SkillService service, Supplier<String> reload, Consumer<Player> settings) {
        this.service = service;
        this.reload = reload;
        this.settings = settings;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "" : args[0];
        switch (action) {
            case "목록" -> list(sender, args.length > 1 ? args[1] : "");
            case "다시읽기" -> sender.sendMessage("§e[스킬] §f" + reload.get());
            case "설정" -> {
                if (sender instanceof Player player) settings.accept(player);
                else sender.sendMessage("§c[스킬] 게임 안에서만 쓸 수 있습니다.");
            }
            case "정보", "지급", "회수", "레벨", "초기화", "재사용", "시전", "책" -> onPlayer(sender, action, args);
            default -> help(sender);
        }
        return true;
    }

    private static void help(CommandSender sender) {
        sender.sendMessage("§e[스킬 관리]");
        sender.sendMessage("§f/스킬관리 설정 §7- 스킬의 수치, 조건, 설명을 고치거나 새로 만듭니다.");
        sender.sendMessage("§f/스킬관리 목록 [검색], 다시읽기");
        sender.sendMessage("§f/스킬관리 정보, 초기화, 재사용 <유저>");
        sender.sendMessage("§f/스킬관리 지급, 회수 <유저> <스킬>");
        sender.sendMessage("§f/스킬관리 레벨 <유저> <스킬> <레벨>");
        sender.sendMessage("§f/스킬관리 시전 <유저> <스킬> [레벨]");
        sender.sendMessage("§f/스킬관리 책 <유저> <스킬> [개수]");
    }

    private void list(CommandSender sender, String search) {
        List<SkillDefinition> found = service.registry().all().stream()
                .filter(skill -> skill.id().contains(search) || skill.name().contains(search) || skill.source().contains(search)).toList();
        sender.sendMessage("§e[스킬] §f" + found.size() + "개");
        found.stream().limit(LIST_LIMIT).forEach(skill -> sender.sendMessage("§f" + skill.name() + " §8" + skill.id() + " §7"
                + skill.category().displayName() + " · " + skill.type().displayName() + (skill.source().isEmpty() ? "" : " · " + skill.source())));
        if (found.size() > LIST_LIMIT) sender.sendMessage("§7나머지는 검색어를 넣어 찾아 주세요.");
    }

    private void onPlayer(CommandSender sender, String action, String[] args) {
        Player player = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
        if (player == null || !service.isLoaded(player)) {
            sender.sendMessage("§c[스킬] 접속 중인 유저를 적어 주세요.");
            return;
        }
        SkillDefinition skill = args.length > 2 ? service.registry().find(args[2]) : null;
        if (NEEDS_SKILL.contains(action) && skill == null) {
            sender.sendMessage("§c[스킬] 스킬을 찾을 수 없습니다. /스킬관리 목록");
            return;
        }
        Integer number = args.length > 3 ? integer(args[3]) : Integer.valueOf(1);
        if (number == null || number < 1) {
            sender.sendMessage("§c[스킬] 1 이상의 숫자를 적어 주세요.");
            return;
        }
        sender.sendMessage("§e[스킬] §f" + switch (action) {
            case "정보" -> info(player);
            case "초기화" -> {
                service.resetPoints(player);
                yield player.getName() + "의 스킬 포인트를 모두 되돌렸습니다.";
            }
            case "재사용" -> {
                service.clearCooldowns(player);
                yield player.getName() + "의 재사용 대기를 모두 없앴습니다.";
            }
            case "지급" -> service.grantSkill(player, skill.id()) ? player.getName() + "에게 스킬을 주었습니다: " + skill.name()
                    : skill.auto() ? "조건을 채우면 저절로 열리는 스킬입니다." : "이미 배운 스킬입니다.";
            case "회수" -> service.revokeSkill(player, skill.id()) ? "스킬을 지웠습니다: " + skill.name() : "배우지 않은 스킬입니다.";
            case "레벨" -> {
                if (!service.hasSkill(player, skill.id())) yield "먼저 스킬을 배워야 합니다.";
                service.setLevel(player, skill, number);
                yield skill.name() + "의 레벨: " + service.getSkillLevel(player, skill.id());
            }
            case "시전" -> {
                String problem = service.castTest(player, skill, number);
                yield problem == null ? "스킬을 시전했습니다: " + skill.name() : problem;
            }
            case "책" -> {
                try {
                    service.core().giveItems(player, service.core().createItems("rpgskill:" + skill.id(), number), "스킬북");
                    yield player.getName() + "에게 " + skill.name() + " 스킬북 " + number + "권을 주었습니다.";
                } catch (IllegalArgumentException e) {
                    yield "책으로 배울 수 없는 스킬입니다.";
                }
            }
            default -> throw new IllegalStateException(action);
        });
    }

    private String info(Player player) {
        List<String> learned = service.registry().all().stream().filter(skill -> service.hasSkill(player, skill.id()))
                .map(skill -> skill.name() + " " + service.getSkillLevel(player, skill.id())).toList();
        return player.getName() + "\n§7남은 포인트: §f" + service.availablePoints(player) + " / " + service.totalPoints(player)
                + "\n§7등록: §f" + String.join(", ", service.describeSlots(player))
                + "\n§7스킬 " + learned.size() + "개: §f" + String.join(", ", learned);
    }

    private static Integer integer(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Stream<String> options = switch (args.length) {
            case 1 -> ACTIONS.stream();
            case 2 -> List.of("목록", "설정", "다시읽기").contains(args[0]) ? Stream.<String>empty()
                    : Bukkit.getOnlinePlayers().stream().map(Player::getName);
            case 3 -> NEEDS_SKILL.contains(args[0]) ? service.registry().all().stream().map(SkillRegistry::commandName) : Stream.<String>empty();
            default -> Stream.<String>empty();
        };
        return options.filter(option -> option.startsWith(args[args.length - 1])).toList();
    }
}
