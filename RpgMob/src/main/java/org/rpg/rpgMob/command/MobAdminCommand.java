package org.rpg.rpgMob.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgMob.RpgMob;
import org.rpg.rpgMob.api.SpawnOptions;
import org.rpg.rpgMob.content.Drop;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.content.Role;
import org.rpg.rpgMob.content.Yaml;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DetailStat;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** /몬스터관리. 몬스터를 부르고, 고치고, 빠진 설정을 찾는다. */
public record MobAdminCommand(RpgMob plugin) implements TabExecutor {

    private static final String PREFIX = "§a[몬스터관리] ";
    private static final int MAX_LEVEL = 1000;
    private static final int MAX_SPAWN = 20;
    private static final double MAX_MULTIPLIER = 1000;
    private static final List<String> SUBCOMMANDS = List.of("목록", "정보", "소환", "추가", "설정", "드롭", "삭제", "경험치", "확인", "리로드");
    private static final List<String> FIELDS = List.of("역할", "공격종류", "최소레벨", "최대레벨", "체력", "공격력", "방어력", "경험치", "돈");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            if (!run(sender, args)) help(sender);
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c[몬스터관리] " + e.getMessage());
        }
        return true;
    }

    /** 형식이 맞지 않으면 false. */
    private boolean run(CommandSender sender, String[] args) {
        if (args.length == 0) return false;
        switch (args[0]) {
            case "목록" -> {
                sender.sendMessage(PREFIX + plugin.mobs().all().size() + "종, 지금 살아 있는 몬스터 " + plugin.spawns().total() + "마리");
                plugin.mobs().all().forEach(def -> sender.sendMessage("§7- §f" + def.id() + " §7" + def.role().name() + " " + def.minLevel() + "~" + def.maxLevel()));
            }
            case "정보" -> {
                if (args.length != 2 && args.length != 3) return false;
                MobDef def = plugin.mobs().require(args[1]);
                info(sender, def, args.length == 3 ? Args.whole(args[2], 1, MAX_LEVEL) : def.minLevel());
            }
            case "소환" -> {
                if (args.length < 2 || args.length > 4) return false;
                MobDef def = plugin.mobs().require(args[1]);
                int level = args.length > 2 ? Args.whole(args[2], 1, MAX_LEVEL) : def.minLevel();
                int amount = args.length > 3 ? Args.whole(args[3], 1, MAX_SPAWN) : 1;
                Player player = Args.self(sender);
                int spawned = 0;
                for (int i = 0; i < amount; i++) {
                    if (plugin.spawns().spawn(def.id(), player.getLocation(), level, SpawnOptions.DEFAULT) != null) spawned++;
                }
                sender.sendMessage(PREFIX + def.id() + " " + level + "레벨 " + spawned + "마리를 불렀습니다." + (spawned < amount ? " §c나머지는 MythicMobs나 다른 플러그인이 막았습니다." : ""));
            }
            case "추가" -> {
                if (args.length != 5) return false;
                Role role = role(args[2]);
                int min = Args.whole(args[3], 1, MAX_LEVEL);
                int max = Args.whole(args[4], min, MAX_LEVEL);
                if (!plugin.spawns().engine().exists(args[1])) throw new IllegalArgumentException("MythicMobs에 없는 몬스터입니다: " + args[1]);
                plugin.files().addMob(args[1], section -> {
                    section.set("role", role.id());
                    section.set("level", List.of(min, max));
                });
                sender.sendMessage(PREFIX + args[1] + "을(를) 등록했습니다. 새로 나오는 몬스터부터 적용됩니다. §7드롭: /몬스터관리 드롭 " + args[1]);
            }
            case "설정" -> {
                if (args.length == 1) {
                    plugin.menus().openSettings(Args.self(sender));
                    return true;
                }
                if (args.length == 2) {
                    plugin.menus().openMob(Args.self(sender), args[1]);
                    return true;
                }
                if (args.length != 4) return false;
                String value = args[3];
                plugin.mobs().edit(args[1], section -> set(section, args[2], value));
                sender.sendMessage(PREFIX + args[1] + "의 " + args[2] + "을(를) " + value + "(으)로 바꿨습니다.");
            }
            case "드롭" -> {
                if (args.length != 2) return false;
                plugin.menus().openMobDrops(Args.self(sender), args[1]);
            }
            case "삭제" -> {
                if (args.length != 2) return false;
                plugin.mobs().remove(args[1]);
                sender.sendMessage(PREFIX + args[1] + "의 등록을 지웠습니다. MythicMobs의 몬스터는 그대로입니다.");
            }
            case "경험치" -> {
                if (args.length != 3) return false;
                Player target = Args.online(args[1]);
                long amount = Args.number(args[2], 1, Integer.MAX_VALUE);
                plugin.exp().add(target, amount);
                sender.sendMessage(PREFIX + target.getName() + "에게 경험치 " + amount + "을(를) 주었습니다.");
            }
            case "확인" -> check(sender);
            case "리로드" -> sender.sendMessage(PREFIX + plugin.reload());
            default -> {
                return false;
            }
        }
        return true;
    }

    private Role role(String text) {
        Collection<Role> roles = plugin.settings().roles().values();
        return roles.stream().filter(role -> role.id().equals(text) || role.name().equals(text)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("없는 역할입니다: " + text + ". " + String.join(", ", roles.stream().map(Role::name).toList()) + " 중에서 고릅니다."));
    }

    private void set(ConfigurationSection section, String field, String value) {
        switch (field) {
            case "역할" -> section.set("role", role(value).id());
            case "공격종류" -> section.set("attack-kind", switch (value) {
                case "물리" -> DamageKind.PHYSICAL.id();
                case "마법" -> DamageKind.MAGIC.id();
                default -> throw new IllegalArgumentException("물리나 마법을 씁니다: " + value);
            });
            case "최소레벨" -> section.set("level", List.of(Args.whole(value, 1, MAX_LEVEL), Yaml.levels(section)[1]));
            case "최대레벨" -> section.set("level", List.of(Yaml.levels(section)[0], Args.whole(value, 1, MAX_LEVEL)));
            case "체력" -> multiply(section, value, DetailStat.MAX_HEALTH);
            case "공격력" -> multiply(section, value, DetailStat.ATTACK, DetailStat.MAGIC_ATTACK);
            case "방어력" -> multiply(section, value, DetailStat.DEFENSE, DetailStat.MAGIC_DEFENSE);
            case "경험치" -> section.set("exp", Args.decimal(value, 0, MAX_MULTIPLIER));
            case "돈" -> section.set("money", Args.decimal(value, 0, MAX_MULTIPLIER));
            default -> throw new IllegalArgumentException("없는 항목입니다: " + field + ". " + String.join(", ", FIELDS) + " 중에서 고릅니다.");
        }
    }

    private static void multiply(ConfigurationSection section, String value, DetailStat... stats) {
        for (DetailStat stat : stats) section.set("stats." + stat.id(), Args.decimal(value, 0, MAX_MULTIPLIER));
    }

    private void info(CommandSender sender, MobDef def, int level) {
        sender.sendMessage(PREFIX + "§f" + def.id() + " §7" + def.role().name() + ", " + level + "레벨, 기본 공격 " + (def.attackKind() == DamageKind.MAGIC ? "마법" : "물리"));
        for (Map.Entry<DetailStat, Double> stat : plugin.stats().of(def, level).entrySet()) {
            sender.sendMessage("§7" + stat.getKey().displayName() + " §f" + Args.format(stat.getValue()));
        }
        sender.sendMessage("§7경험치 §f" + Args.format(plugin.settings().exp().at(level) * def.role().exp() * def.exp())
                + " §7돈 §f" + Args.format(plugin.settings().money().at(level) * def.role().money() * def.money()));
        for (Drop drop : def.drops()) sender.sendMessage("§7드롭 §f" + String.join(", ", drop.items()) + " §e" + drop.chance() + "%");
        if (!def.role().elite()) sender.sendMessage("§7사냥터의 공통 드롭은 /사냥터관리 드롭으로 봅니다.");
    }

    private void check(CommandSender sender) {
        List<String> problems = plugin.findProblems();
        sender.sendMessage(problems.isEmpty() ? PREFIX + "빠진 것이 없습니다." : PREFIX + "확인할 것 " + problems.size() + "개");
        problems.forEach(problem -> sender.sendMessage("§7- §f" + problem));
    }

    private static void help(CommandSender sender) {
        sender.sendMessage(PREFIX + "명령어");
        sender.sendMessage("§f/몬스터관리 목록, 확인, 리로드");
        sender.sendMessage("§f/몬스터관리 설정 [몬스터] §7창에서 고치기");
        sender.sendMessage("§f/몬스터관리 정보 <몬스터> [레벨]");
        sender.sendMessage("§f/몬스터관리 소환 <몬스터> [레벨] [마리]");
        sender.sendMessage("§f/몬스터관리 추가 <MythicMobs 이름> <역할> <최소 레벨> <최대 레벨>");
        sender.sendMessage("§f/몬스터관리 설정 <몬스터> <항목> <값> §7숫자는 역할 값에 곱하는 배율");
        sender.sendMessage("§f/몬스터관리 드롭 <몬스터>, 삭제 <몬스터>");
        sender.sendMessage("§f/몬스터관리 경험치 <유저> <양>");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String typed = args[args.length - 1];
        if (args.length == 1) return Args.match(typed, SUBCOMMANDS);
        return Args.match(typed, switch (args[0]) {
            case "정보", "소환", "드롭", "삭제" -> args.length == 2 ? plugin.mobs().ids() : List.of();
            case "추가" -> args.length == 2 ? plugin.spawns().engine().names() : args.length == 3 ? roleNames() : List.<String>of();
            case "설정" -> args.length == 2 ? plugin.mobs().ids() : args.length == 3 ? FIELDS : args.length != 4 ? List.<String>of()
                    : args[2].equals("역할") ? roleNames() : args[2].equals("공격종류") ? List.of("물리", "마법") : List.<String>of();
            case "경험치" -> args.length == 2 ? Bukkit.getOnlinePlayers().stream().map(Player::getName).toList() : List.of();
            default -> List.of();
        });
    }

    private List<String> roleNames() {
        return plugin.settings().roles().values().stream().map(Role::name).toList();
    }
}
