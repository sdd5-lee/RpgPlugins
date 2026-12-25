package org.rpg.rpgMob.command;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgMob.RpgMob;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.gui.DropMenu;
import org.rpg.rpgMob.mob.MobEngine;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/** /사냥터관리. 사냥터의 구역, 스폰, 드롭을 정한다. */
public record GroundAdminCommand(RpgMob plugin) implements TabExecutor {

    private static final String PREFIX = "§a[사냥터관리] ";
    /** 스포너의 파일 이름에도 쓰므로 영어만 받는다. */
    private static final Pattern ID = Pattern.compile("[a-z0-9_]+");
    private static final int MAX_LEVEL = 1000;
    private static final int MAX_MOBS = 500;
    private static final int DEFAULT_COOLDOWN = 10;
    private static final int MAX_COOLDOWN = 86400;
    private static final List<String> SUBCOMMANDS = List.of("목록", "생성", "구역", "높이", "최대", "스폰", "스폰목록", "스폰삭제", "드롭");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            if (!run(sender, args)) help(sender);
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c[사냥터관리] " + e.getMessage());
        }
        return true;
    }

    /** 형식이 맞지 않으면 false. */
    private boolean run(CommandSender sender, String[] args) {
        if (args.length == 0) return false;
        switch (args[0]) {
            case "목록" -> list(sender);
            case "생성" -> {
                if (args.length < 5) return false;
                create(sender, args);
            }
            case "구역" -> {
                if (args.length != 3 || !args[2].equals("1") && !args[2].equals("2")) return false;
                Location at = Args.self(sender).getLocation();
                Ground ground = plugin.grounds().store().edit(args[1], section -> corner(section, at, args[2].equals("1") ? "from" : "to"));
                Ground.Area area = ground.area();
                sender.sendMessage(PREFIX + ground.name() + " 구역: " + area.world() + " (" + area.minX() + ", " + area.minZ() + ") ~ (" + area.maxX() + ", " + area.maxZ()
                        + "), 높이 " + area.minY() + "~" + area.maxY());
            }
            case "높이" -> {
                if (args.length != 4) return false;
                int low = Args.whole(args[2], -2048, 2048);
                int high = Args.whole(args[3], low, 2048);
                plugin.grounds().store().edit(args[1], section -> height(section, low, high));
                sender.sendMessage(PREFIX + args[1] + "의 높이를 " + low + "~" + high + "로 정했습니다.");
            }
            case "최대" -> {
                if (args.length != 5) return false;
                int base = Args.whole(args[2], 0, MAX_MOBS);
                int perPlayer = Args.whole(args[3], 0, MAX_MOBS);
                int limit = Args.whole(args[4], base, MAX_MOBS);
                plugin.grounds().store().edit(args[1], section -> maxMobs(section, base, perPlayer, limit));
                sender.sendMessage(PREFIX + args[1] + ": 기본 " + base + "마리, 1명마다 +" + perPlayer + "마리, 최대 " + limit + "마리");
            }
            case "스폰" -> {
                if (args.length != 4 && args.length != 5) return false;
                spawner(sender, args);
            }
            case "스폰목록" -> {
                if (args.length != 2) return false;
                plugin.grounds().store().require(args[1]);
                List<MobEngine.SpawnPoint> spawners = plugin.spawns().engine().spawners(args[1]);
                sender.sendMessage(PREFIX + args[1] + " 스포너 " + spawners.size() + "개");
                spawners.forEach(point -> sender.sendMessage("§7- §f" + point.name() + " §7" + point.mob() + " (" + point.location() + ") " + point.alive() + "/" + point.max() + "마리"));
            }
            case "스폰삭제" -> {
                if (args.length != 2) return false;
                if (!plugin.spawns().engine().removeSpawner(args[1])) throw new IllegalArgumentException("사냥터에 만든 스포너가 아닙니다: " + args[1]);
                sender.sendMessage(PREFIX + args[1] + " 스포너를 지웠습니다.");
            }
            case "드롭" -> {
                if (args.length != 2) return false;
                plugin.grounds().store().require(args[1]);
                Player player = Args.self(sender);
                new DropMenu<>(plugin, plugin.grounds().store(), args[1], Ground::drops, plugin.items()).open(player);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void list(CommandSender sender) {
        sender.sendMessage(PREFIX + plugin.grounds().store().all().size() + "곳");
        for (Ground ground : plugin.grounds().store().all()) {
            int players = plugin.grounds().players(ground);
            sender.sendMessage("§7- §f" + ground.id() + " §7" + ground.name() + " " + ground.minLevel() + "~" + ground.maxLevel() + "레벨, "
                    + (ground.area() == null ? "§c구역 없음" : "유저 " + players + "명, 일반 몬스터 " + plugin.spawns().count(ground.id()) + "/" + ground.mobCap(players) + "마리"));
        }
    }

    private void create(CommandSender sender, String[] args) {
        String id = args[1];
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("이름에는 영어 소문자, 숫자, _만 쓸 수 있습니다.");
        int min = Args.whole(args[2], 1, MAX_LEVEL);
        int max = Args.whole(args[3], min, MAX_LEVEL);
        String name = String.join(" ", Arrays.copyOfRange(args, 4, args.length));
        plugin.addGround(id, section -> {
            section.set("name", name);
            section.set("level", List.of(min, max));
            maxMobs(section, 20, 5, 50);
        });
        sender.sendMessage(PREFIX + name + "을(를) 만들었습니다. 모서리에 서서 §f/사냥터관리 구역 " + id + " 1§a, §f2§a를 해 주세요.");
    }

    private static void maxMobs(ConfigurationSection section, int base, int perPlayer, int limit) {
        section.set("max-mobs.base", base);
        section.set("max-mobs.per-player", perPlayer);
        section.set("max-mobs.limit", limit);
    }

    /** 처음 정하거나 다른 월드로 옮기면 두 모서리를 모두 여기로 하고, 높이는 월드 전체로 한다. */
    private static void corner(ConfigurationSection section, Location at, String key) {
        String world = at.getWorld().getName();
        if (!world.equals(section.getString("area.world"))) {
            section.set("area.world", world);
            section.set("area.from", List.of(at.getBlockX(), at.getWorld().getMinHeight(), at.getBlockZ()));
            section.set("area.to", List.of(at.getBlockX(), at.getWorld().getMaxHeight(), at.getBlockZ()));
            return;
        }
        int y = section.getIntegerList("area." + key).get(1);
        section.set("area." + key, List.of(at.getBlockX(), y, at.getBlockZ()));
    }

    private static void height(ConfigurationSection section, int low, int high) {
        if (!section.contains("area")) throw new IllegalArgumentException("구역을 먼저 정해 주세요.");
        List<Integer> from = section.getIntegerList("area.from");
        List<Integer> to = section.getIntegerList("area.to");
        section.set("area.from", List.of(from.get(0), low, from.get(2)));
        section.set("area.to", List.of(to.get(0), high, to.get(2)));
    }

    private void spawner(CommandSender sender, String[] args) {
        Ground ground = plugin.grounds().store().require(args[1]);
        MobDef def = plugin.mobs().require(args[2]);
        int max = Args.whole(args[3], 1, MAX_MOBS);
        int cooldown = args.length == 5 ? Args.whole(args[4], 1, MAX_COOLDOWN) : DEFAULT_COOLDOWN;
        Location at = Args.self(sender).getLocation();
        if (!ground.contains(at)) throw new IllegalArgumentException("사냥터 구역 안에서 만들어 주세요.");
        String name = plugin.spawns().engine().createSpawner(ground.id(), def.id(), at, max, ground.minLevel(), ground.maxLevel(), cooldown);
        sender.sendMessage(PREFIX + name + " 스포너를 만들었습니다. " + ground.minLevel() + "~" + ground.maxLevel() + "레벨, 최대 " + max + "마리, " + cooldown + "초마다");
    }

    private static void help(CommandSender sender) {
        sender.sendMessage(PREFIX + "명령어");
        sender.sendMessage("§f/사냥터관리 목록");
        sender.sendMessage("§f/사냥터관리 생성 <이름> <최소 레벨> <최대 레벨> <보이는 이름>");
        sender.sendMessage("§f/사냥터관리 구역 <사냥터> <1|2> §7서 있는 곳이 모서리");
        sender.sendMessage("§f/사냥터관리 높이 <사냥터> <아래> <위>");
        sender.sendMessage("§f/사냥터관리 최대 <사냥터> <기본> <1명마다> <한도>");
        sender.sendMessage("§f/사냥터관리 스폰 <사냥터> <몬스터> <최대 수> [쿨타임(초)]");
        sender.sendMessage("§f/사냥터관리 스폰목록 <사냥터>, 스폰삭제 <스포너>");
        sender.sendMessage("§f/사냥터관리 드롭 <사냥터>");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String typed = args[args.length - 1];
        if (args.length == 1) return Args.match(typed, SUBCOMMANDS);
        if (args.length == 2 && args[0].equals("스폰삭제")) {
            return Args.match(typed, plugin.grounds().store().ids().stream()
                    .flatMap(ground -> plugin.spawns().engine().spawners(ground).stream()).map(MobEngine.SpawnPoint::name).toList());
        }
        if (args.length == 2 && !args[0].equals("목록") && !args[0].equals("생성")) return Args.match(typed, plugin.grounds().store().ids());
        if (args.length == 3 && args[0].equals("구역")) return Args.match(typed, List.of("1", "2"));
        if (args.length == 3 && args[0].equals("스폰")) return Args.match(typed, plugin.mobs().ids());
        return List.of();
    }
}
