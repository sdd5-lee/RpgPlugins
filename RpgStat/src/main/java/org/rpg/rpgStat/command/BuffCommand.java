package org.rpg.rpgStat.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.buff.BuffDefinition;
import org.rpg.rpgStat.core.StatService;
import org.rpg.rpgStat.gui.StatGui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** /버프. 콘솔 명령어를 실행할 수 있는 다른 플러그인도 이것으로 효과를 건다. */
public final class BuffCommand implements TabExecutor {

    private static final double MAX_SECONDS = 86_400;

    private final StatService service;

    public BuffCommand(StatService service) {
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 2) {
            sendHelp(sender);
            return true;
        }
        List<LivingEntity> targets = targets(sender, args[1]);
        if (targets.isEmpty()) {
            sender.sendMessage("§c대상을 찾을 수 없습니다: " + args[1]);
            return true;
        }
        switch (args[0]) {
            case "적용" -> apply(sender, targets, args);
            case "해제" -> remove(sender, targets, args);
            case "목록" -> targets.forEach(target -> list(sender, target));
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§e/버프 적용 <대상> <효과> [단계 1~3] [초] [건 대상] §7- 초가 0이면 기본 시간");
        sender.sendMessage("§e/버프 해제 <대상> <효과|전부>");
        sender.sendMessage("§e/버프 목록 <대상>");
        sender.sendMessage("§7대상은 유저 이름, UUID, @p 같은 선택자를 쓸 수 있습니다.");
    }

    private void apply(CommandSender sender, List<LivingEntity> targets, String[] args) {
        BuffDefinition buff = args.length >= 3 ? service.buffRegistry().find(args[2]) : null;
        if (buff == null) {
            sender.sendMessage("§c없는 효과입니다. 탭 키로 목록을 볼 수 있습니다.");
            return;
        }
        Integer tier = args.length >= 4 ? CommandUtil.integer(args[3]) : Integer.valueOf(1);
        if (tier == null || tier < 1 || tier > BuffDefinition.MAX_TIER) {
            sender.sendMessage("§c단계는 1부터 3까지입니다.");
            return;
        }
        double seconds = args.length >= 5 ? seconds(args[4]) : 0;
        if (seconds < 0) {
            sender.sendMessage("§c시간은 0부터 " + (int) MAX_SECONDS + "초까지입니다.");
            return;
        }
        LivingEntity source = null;
        if (args.length >= 6) {
            List<LivingEntity> sources = targets(sender, args[5]);
            if (sources.size() != 1) {
                sender.sendMessage("§c건 대상은 하나여야 합니다: " + args[5]);
                return;
            }
            source = sources.getFirst();
        }
        int applied = 0;
        for (LivingEntity target : targets) {
            if (service.applyBuff(target, buff.id(), tier, (int) Math.round(seconds * 20), source)) applied++;
        }
        sender.sendMessage((applied > 0 ? "§a" : "§c") + buff.name() + " " + tier + "단계: " + applied + "/" + targets.size() + "명에게 적용했습니다.");
    }

    private void remove(CommandSender sender, List<LivingEntity> targets, String[] args) {
        if (args.length < 3) {
            sendHelp(sender);
            return;
        }
        int removed = 0;
        for (LivingEntity target : targets) {
            if (args[2].equals("전부")) {
                if (!service.getBuffs(target).isEmpty()) removed++;
                service.clearBuffs(target, true);
            } else if (service.removeBuff(target, args[2])) {
                removed++;
            }
        }
        sender.sendMessage("§a" + removed + "명의 효과를 해제했습니다.");
    }

    private void list(CommandSender sender, LivingEntity target) {
        List<BuffView> buffs = service.getBuffs(target);
        sender.sendMessage("§e" + target.getName() + "§f에게 걸린 효과: " + (buffs.isEmpty() ? "없음" : ""));
        for (BuffView buff : buffs) {
            sender.sendMessage((buff.harmful() ? "§c" : "§a") + buff.displayName() + " " + buff.tier() + "단계 §7"
                    + (buff.persistent() ? "풀어 줄 때까지" : StatGui.number(buff.remainingTicks() / 20.0) + "초"));
        }
    }

    /** 잘못된 값이면 -1. */
    private static double seconds(String text) {
        try {
            double value = Double.parseDouble(text);
            return value >= 0 && value <= MAX_SECONDS ? value : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static List<LivingEntity> targets(CommandSender sender, String text) {
        List<Entity> found = new ArrayList<>();
        if (text.startsWith("@")) {
            try {
                found.addAll(Bukkit.selectEntities(sender, text));
            } catch (IllegalArgumentException e) {
                return List.of();
            }
        } else {
            Entity entity = Bukkit.getPlayerExact(text);
            if (entity == null) {
                try {
                    entity = Bukkit.getEntity(UUID.fromString(text));
                } catch (IllegalArgumentException ignored) {
                    // 유저 이름도 UUID도 아니다
                }
            }
            if (entity != null) found.add(entity);
        }
        List<LivingEntity> result = new ArrayList<>();
        for (Entity entity : found) {
            if (entity instanceof LivingEntity living) result.add(living);
        }
        return result;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return switch (args.length) {
            case 1 -> CommandUtil.match(args[0], List.of("적용", "해제", "목록"));
            case 2, 6 -> CommandUtil.match(args[args.length - 1], CommandUtil.playerNames());
            case 3 -> {
                List<String> names = new ArrayList<>(service.buffRegistry().all().stream().map(BuffDefinition::commandName).toList());
                if (args[0].equals("해제")) names.add("전부");
                yield CommandUtil.match(args[2], names);
            }
            case 4 -> args[0].equals("적용") ? CommandUtil.match(args[3], List.of("1", "2", "3")) : List.of();
            default -> List.of();
        };
    }
}
