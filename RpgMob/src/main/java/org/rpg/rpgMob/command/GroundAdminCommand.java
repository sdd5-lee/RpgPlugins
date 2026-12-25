package org.rpg.rpgMob.command;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgMob.RpgMob;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.ground.Spot;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** /사냥터관리. 사냥터의 구역, 몬스터가 나오는 자리, 드롭을 정한다. */
public record GroundAdminCommand(RpgMob plugin) implements TabExecutor {

    private static final String PREFIX = "§a[사냥터관리] ";
    private static final Pattern ID = Pattern.compile("[a-z0-9_]+");
    private static final int MAX_LEVEL = 1000;
    private static final int MAX_MOBS = 500;
    private static final Pattern SPOT_ID = Pattern.compile("[\\p{L}\\p{N}_-]+");
    private static final List<String> SUBCOMMANDS = List.of("목록", "설정", "생성", "구역", "높이", "최대", "자리", "자리추가", "자리이동", "자리삭제", "스포너정리", "드롭");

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
            case "설정" -> {
                if (args.length != 2) return false;
                plugin.menus().openGround(Args.self(sender), args[1]);
            }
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
            case "자리" -> {
                if (args.length != 2) return false;
                spots(sender, plugin.grounds().store().require(args[1]));
            }
            case "자리추가" -> {
                if (args.length < 6) return false;
                addSpot(sender, args);
            }
            case "자리이동" -> {
                if (args.length != 3) return false;
                Location at = Args.self(sender).getLocation();
                plugin.grounds().store().edit(args[1], section -> place(spot(section, args[2]), at));
                sender.sendMessage(PREFIX + args[2] + " 자리를 여기로 옮겼습니다.");
            }
            case "자리삭제" -> {
                if (args.length != 3) return false;
                plugin.grounds().store().edit(args[1], section -> {
                    spot(section, args[2]);
                    section.set("spots." + args[2], null);
                });
                sender.sendMessage(PREFIX + args[2] + " 자리를 지웠습니다.");
            }
            case "스포너정리" -> sender.sendMessage(PREFIX + "예전 방식의 스포너 " + plugin.spawns().engine().removeOldSpawners() + "개를 지웠습니다.");
            case "드롭" -> {
                if (args.length != 2) return false;
                plugin.menus().openGroundDrops(Args.self(sender), args[1]);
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
        plugin.files().addGround(id, section -> {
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

    private void spots(CommandSender sender, Ground ground) {
        sender.sendMessage(PREFIX + ground.name() + "의 자리 " + ground.spots().size() + "곳");
        for (Spot spot : ground.spots()) {
            Spot.Center at = spot.at();
            sender.sendMessage("§7- §f" + spot.id() + " §7" + spot.minLevel() + "~" + spot.maxLevel() + "레벨 " + (at == null ? "§c위치 없음§7" : at.x() + ", " + at.y() + ", " + at.z())
                    + " §f" + mobs(spot) + " §7지금 " + plugin.spots().alive(ground, spot) + "마리");
        }
    }

    private static String mobs(Spot spot) {
        return String.join(", ", spot.mobs().entrySet().stream().map(entry -> entry.getKey() + " " + entry.getValue()).toList());
    }

    private void addSpot(CommandSender sender, String[] args) {
        Location at = Args.self(sender).getLocation();
        String id = args[2];
        if (!SPOT_ID.matcher(id).matches()) throw new IllegalArgumentException("자리의 이름에는 글자, 숫자, -, _만 쓸 수 있습니다: " + id);
        int min = Args.whole(args[3], 1, MAX_LEVEL);
        int max = Args.whole(args[4], min, MAX_LEVEL);
        Map<String, Integer> mobs = new LinkedHashMap<>();
        for (String text : Arrays.copyOfRange(args, 5, args.length)) {
            String[] parts = text.split(":", 2);
            plugin.mobs().require(parts[0]);
            mobs.merge(parts[0], parts.length == 1 ? 1 : Args.whole(parts[1], 1, Spot.MAX_MOBS), Integer::sum);
        }
        if (!plugin.grounds().store().require(args[1]).contains(at)) throw new IllegalArgumentException("사냥터 구역 안에서 만들어 주세요.");
        plugin.grounds().store().edit(args[1], section -> {
            if (section.contains("spots." + id)) throw new IllegalArgumentException("이미 있는 자리입니다: " + id);
            ConfigurationSection spot = section.createSection("spots." + id);
            place(spot, at);
            spot.set("level", List.of(min, max));
            mobs.forEach((mob, count) -> spot.set("mobs." + mob, count));
        });
        sender.sendMessage(PREFIX + id + " 자리를 만들었습니다. 여기에서 7×7칸 안에 나옵니다. 숫자는 §f/사냥터관리 설정 " + args[1] + "§a에서 고칩니다.");
    }

    private static ConfigurationSection spot(ConfigurationSection ground, String id) {
        ConfigurationSection spot = ground.getConfigurationSection("spots." + id);
        if (spot == null) throw new IllegalArgumentException("없는 자리입니다: " + id);
        return spot;
    }

    private static void place(ConfigurationSection spot, Location at) {
        spot.set("place.world", at.getWorld().getName());
        spot.set("place.x", at.getBlockX() + 0.5);
        spot.set("place.y", at.getBlockY());
        spot.set("place.z", at.getBlockZ() + 0.5);
    }

    private static void help(CommandSender sender) {
        sender.sendMessage(PREFIX + "명령어");
        sender.sendMessage("§f/사냥터관리 목록, 설정 <사냥터> §7창에서 고치기");
        sender.sendMessage("§f/사냥터관리 생성 <이름> <최소 레벨> <최대 레벨> <보이는 이름>");
        sender.sendMessage("§f/사냥터관리 구역 <사냥터> <1|2> §7서 있는 곳이 모서리");
        sender.sendMessage("§f/사냥터관리 높이 <사냥터> <아래> <위>");
        sender.sendMessage("§f/사냥터관리 최대 <사냥터> <기본> <1명마다> <한도>");
        sender.sendMessage("§f/사냥터관리 자리 <사냥터> §7몬스터가 나오는 자리 보기");
        sender.sendMessage("§f/사냥터관리 자리추가 <사냥터> <자리 이름> <최소 레벨> <최대 레벨> <몬스터:수> [몬스터:수] §7서 있는 곳이 7×7칸의 가운데");
        sender.sendMessage("§f/사냥터관리 자리이동 <사냥터> <자리>, 자리삭제 <사냥터> <자리>");
        sender.sendMessage("§f/사냥터관리 스포너정리 §7예전 방식의 스포너 지우기");
        sender.sendMessage("§f/사냥터관리 드롭 <사냥터>");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String typed = args[args.length - 1];
        if (args.length == 1) return Args.match(typed, SUBCOMMANDS);
        if (args.length == 2 && !args[0].equals("목록") && !args[0].equals("생성") && !args[0].equals("스포너정리")) return Args.match(typed, plugin.grounds().store().ids());
        if (args.length == 3 && args[0].equals("구역")) return Args.match(typed, List.of("1", "2"));
        if (args.length == 3 && (args[0].equals("자리이동") || args[0].equals("자리삭제"))) {
            Ground ground = plugin.grounds().store().get(args[1]);
            return ground == null ? List.of() : Args.match(typed, ground.spots().stream().map(Spot::id).toList());
        }
        if (args.length >= 6 && args[0].equals("자리추가")) return Args.match(typed, plugin.mobs().ids().stream().map(id -> id + ":").toList());
        return List.of();
    }
}
