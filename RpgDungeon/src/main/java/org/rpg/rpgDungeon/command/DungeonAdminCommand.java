package org.rpg.rpgDungeon.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.RpgDungeon;
import org.rpg.rpgDungeon.content.Boss;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.look.Looks;
import org.rpg.rpgDungeon.look.Preview;
import org.rpg.rpgDungeon.run.Arena;
import org.rpg.rpgDungeon.run.Member;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Stage;
import org.rpg.rpgDungeon.run.Text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** /던전관리. 인자 없이 쓰면 관리 창을 연다. */
public final class DungeonAdminCommand implements TabExecutor {

    private static final String ALL = "모두";
    private static final String PUZZLE = "퍼즐";

    private interface Action {
        void run(CommandSender sender, String[] args);
    }

    private record Sub(String usage, String help, Action action) {
    }

    private final RpgDungeon plugin;
    private final Map<String, Sub> subs = new LinkedHashMap<>();

    public DungeonAdminCommand(RpgDungeon plugin) {
        this.plugin = plugin;
        subs.put("시험", new Sub("<던전> [퍼즐]", "인원, 조건, 입구를 보지 않고 들어가기", this::test));
        subs.put("체력", new Sub("<%>", "지금 싸우는 보스의 체력 바꾸기", this::health));
        subs.put("기믹", new Sub("<성공, 실패>", "진행 중인 기믹이나 퍼즐 끝내기", this::gimmick));
        subs.put("이펙트", new Sub("<이름>", "보스의 이펙트를 앞에서 미리 보기", (sender, args) -> Preview.show(plugin.services(), player(sender), need(args, 0, "이펙트의 이름"))));
        subs.put("완드", new Sub("", "보스를 소환하는 완드 받기", (sender, args) -> giveWand(player(sender))));
        subs.put("목록", new Sub("", "열린 던전 보기", (sender, args) -> list(sender)));
        subs.put("닫기", new Sub("<번호, 모두>", "던전을 닫고 모두 돌려보내기", this::close));
        subs.put("횟수", new Sub("<유저> [보스]", "오늘 받은 보상 횟수. 보스를 적으면 0으로 되돌림", this::counts));
        subs.put("방갱신", new Sub("", "맵을 고친 뒤 다음부터 다시 복사하기", (sender, args) -> refresh(sender)));
        subs.put("확인", new Sub("", "빠진 것 찾기", (sender, args) -> check(sender)));
        subs.put("다시읽기", new Sub("", "설정 파일 다시 읽기", (sender, args) -> tell(sender, plugin.reload())));
    }

    private static void tell(CommandSender sender, String message) {
        sender.sendMessage(Text.PREFIX + message);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 && sender instanceof Player player) {
            plugin.editor().openHub(player, null);
            return true;
        }
        Sub sub = args.length == 0 ? null : subs.get(args[0]);
        if (sub == null) {
            subs.forEach((name, each) -> sender.sendMessage("§e/던전관리 " + name + (each.usage().isEmpty() ? "" : " " + each.usage()) + " §7" + each.help()));
            return true;
        }
        try {
            sub.action().run(sender, Arrays.copyOfRange(args, 1, args.length));
        } catch (IllegalArgumentException e) {
            tell(sender, "§c" + e.getMessage());
        }
        return true;
    }

    private static String need(String[] args, int index, String what) {
        if (args.length <= index) throw new IllegalArgumentException(what + "을(를) 적어 주세요.");
        return args[index];
    }

    private static Player player(CommandSender sender) {
        if (sender instanceof Player player) return player;
        throw new IllegalArgumentException("접속한 유저만 쓸 수 있습니다.");
    }

    // ==========================================
    // 시험하기
    // ==========================================

    private void test(CommandSender sender, String[] args) {
        need(args, 0, "던전");
        boolean puzzle = args.length > 1 && args[args.length - 1].equals(PUZZLE);
        Dungeon dungeon = DungeonCommand.find(plugin, puzzle ? Arrays.copyOf(args, args.length - 1) : args, 0);
        if (dungeon == null) throw new IllegalArgumentException("없거나 잠긴 던전입니다: " + args[0]);
        plugin.entrance().request(player(sender), dungeon, puzzle, false, true);
    }

    private Stage stage(CommandSender sender) {
        return plugin.arenas().of(player(sender)).stream().map(Arena::stage).filter(Objects::nonNull).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("도전 중인 던전 안이나 소환한 보스 근처에서 써 주세요."));
    }

    private void health(CommandSender sender, String[] args) {
        double percent;
        try {
            percent = Double.parseDouble(need(args, 0, "체력(%)").replace("%", ""));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("체력은 숫자로 적어 주세요. 예: 71");
        }
        if (!(percent >= 0 && percent <= 100)) throw new IllegalArgumentException("체력은 0부터 100까지입니다.");
        if (!stage(sender).setHealth(percent)) throw new IllegalArgumentException("체력을 바꿀 몬스터가 없습니다.");
        tell(sender, "체력을 바꿨습니다.");
    }

    private void gimmick(CommandSender sender, String[] args) {
        boolean success = switch (need(args, 0, "성공이나 실패")) {
            case "성공" -> true;
            case "실패" -> false;
            default -> throw new IllegalArgumentException("성공이나 실패를 적어 주세요.");
        };
        if (!stage(sender).finishGimmick(success)) throw new IllegalArgumentException("지금 끝낼 기믹이 없습니다.");
    }

    private void giveWand(Player player) {
        plugin.core().giveItems(player, List.of(plugin.wand().create()), "보스 소환 완드");
        tell(player, "보스 소환 완드를 받았습니다. §e우클릭§f해서 보스를 고르고, 땅을 보고 §e좌클릭§f하면 소환합니다.");
    }

    private Looks looks() {
        return new Looks(plugin.services().mobs());
    }

    // ==========================================
    // 열린 던전
    // ==========================================

    private void list(CommandSender sender) {
        List<Run> runs = plugin.runs().all();
        tell(sender, "열린 던전 " + runs.size() + "개");
        for (Run run : runs) {
            sender.sendMessage("§e" + run.number() + "번 §f" + run.dungeon().name() + " §7" + run.state().displayName() + " · "
                    + run.members().stream().map(Member::name).collect(Collectors.joining(", ")));
        }
    }

    private void close(CommandSender sender, String[] args) {
        String target = need(args, 0, "번호");
        List<Run> chosen = plugin.runs().all().stream().filter(run -> target.equals(ALL) || target.equals(String.valueOf(run.number()))).toList();
        if (chosen.isEmpty()) throw new IllegalArgumentException("그런 던전이 열려 있지 않습니다: " + target);
        chosen.forEach(plugin.runs()::close);
        tell(sender, "던전 " + chosen.size() + "개를 닫았습니다.");
    }

    private void refresh(CommandSender sender) {
        plugin.rooms().refresh();
        tell(sender, "다음에 여는 던전부터 맵을 다시 복사합니다. 지금 열린 던전은 그대로입니다.");
    }

    // ==========================================
    // 기록과 확인
    // ==========================================

    private void counts(CommandSender sender, String[] args) {
        Player target = Bukkit.getPlayerExact(need(args, 0, "유저"));
        if (target == null) throw new IllegalArgumentException("접속 중인 유저가 아닙니다: " + args[0]);
        if (args.length > 1) {
            if (!plugin.content().bosses().exists(args[1])) throw new IllegalArgumentException("없는 보스입니다: " + args[1]);
            plugin.daily().reset(target, args[1]);
            tell(sender, target.getName() + "님의 " + args[1] + " 횟수를 0으로 되돌렸습니다.");
            return;
        }
        tell(sender, target.getName() + "님이 오늘 받은 보상");
        for (Boss boss : plugin.content().bosses().all()) {
            sender.sendMessage("§7- §f" + boss.name() + " §7(" + boss.id() + ") §f" + plugin.daily().used(target, boss.id()) + "/" + plugin.daily().limit());
        }
    }

    private void check(CommandSender sender) {
        List<String> problems = new ArrayList<>(plugin.content().findProblems(plugin.services().mobs().getMobIds()));
        problems.addAll(plugin.content().findMissingLooks(looks().names()));
        tell(sender, problems.isEmpty() ? "§a빠진 것이 없습니다." : "살펴볼 것 " + problems.size() + "개");
        problems.forEach(problem -> sender.sendMessage("§7- §f" + problem));
    }

    // ==========================================
    // 자동 완성
    // ==========================================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return DungeonCommand.complete(subs.keySet(), args[0]);
        String typed = args[args.length - 1];
        return switch (args[0]) {
            case "시험" -> args.length == 2 ? DungeonCommand.complete(plugin.content().dungeons().ids(), typed) : DungeonCommand.complete(List.of(PUZZLE), typed);
            case "이펙트" -> DungeonCommand.complete(looks().names(), typed);
            case "기믹" -> DungeonCommand.complete(List.of("성공", "실패"), typed);
            case "닫기" -> DungeonCommand.complete(Stream.concat(plugin.runs().all().stream().map(run -> String.valueOf(run.number())), Stream.of(ALL)).toList(), typed);
            case "횟수" -> args.length == 2 ? null : DungeonCommand.complete(plugin.content().bosses().ids(), typed);
            default -> List.of();
        };
    }
}
