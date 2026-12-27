package org.rpg.rpgTrigger.content;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 할 일의 글에 든 {@code {player}}, {@code {1}} 같은 자리. */
final class Placeholders {

    private static final Pattern SLOT = Pattern.compile("\\{(player|uuid|world|all|[1-9])}");
    /** 콘솔 명령어에 넣어도 되는 값. {@code @a}로 모두를 고르거나 음수를 넣어 돈을 거꾸로 받는 것을 막는다. */
    private static final Pattern SAFE = Pattern.compile("[\\p{L}\\p{N}_][\\p{L}\\p{N}_.,!?~%:-]*");
    private static final String ALL = "all";

    private Placeholders() {
    }

    /** 명령어 뒤에 적어야 하는 값의 수. */
    static int needed(String text) {
        return SLOT.matcher(text).results().map(found -> found.group(1)).mapToInt(name -> name.equals(ALL) ? 1 : isIndex(name) ? Integer.parseInt(name) : 0)
                .max().orElse(0);
    }

    private static boolean isIndex(String name) {
        return Character.isDigit(name.charAt(0));
    }

    /** 바뀐 글은 다시 보지 않으므로, 유저가 적은 값에 {@code {player}}가 들어 있어도 그대로 남는다. */
    static String fill(String text, Action.Context context) {
        Player player = context.player();
        List<String> args = context.args();
        return SLOT.matcher(text).replaceAll(found -> Matcher.quoteReplacement(switch (found.group(1)) {
            case "player" -> player.getName();
            case "uuid" -> player.getUniqueId().toString();
            case "world" -> player.getWorld().getName();
            case ALL -> String.join(" ", args);
            default -> argument(args, found);
        }));
    }

    private static String argument(List<String> args, MatchResult found) {
        int index = Integer.parseInt(found.group(1)) - 1;
        return index < args.size() ? args.get(index) : "";
    }

    /** 콘솔 명령어에 넣을 수 없는 값. 없으면 null. */
    static String unsafe(String text, List<String> args) {
        if (needed(text) == 0) return null;
        return args.stream().filter(arg -> !SAFE.matcher(arg).matches()).findFirst().orElse(null);
    }
}
