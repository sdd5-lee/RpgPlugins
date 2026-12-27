package org.rpg.rpgTrigger.run;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgTrigger.content.Action;
import org.rpg.rpgTrigger.content.Kind;
import org.rpg.rpgTrigger.content.Trigger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/** 조건과 기다리는 시간을 확인하고, 할 일을 차례로 한다. */
public final class TriggerRunner {

    private static final String COOLDOWNS = "cooldowns";
    private static final long SECOND = 1000;
    private static final int MINUTE = 60;
    private static final int HOUR = 60 * MINUTE;
    /** 트리거의 명령어가 다시 트리거를 부르는 것이 끝없이 이어지면 서버가 멈춘다. */
    private static final int MAX_DEPTH = 5;
    /** 한 유저가 동시에 기다릴 수 있는 수. */
    private static final int MAX_WAITING = 20;

    private final Plugin plugin;
    private final RpgCoreApi core;
    private final Consumer<Player> onAreaMoved;
    private final Map<UUID, Integer> waiting = new HashMap<>();
    private int depth;

    /** @param onAreaMoved 구역 트리거가 유저를 옮긴 뒤에 할 일 */
    public TriggerRunner(Plugin plugin, RpgCoreApi core, Consumer<Player> onAreaMoved) {
        this.plugin = plugin;
        this.core = core;
        this.onAreaMoved = onAreaMoved;
    }

    /** 유저가 움직인 트리거. 쓸 수 없으면 이유를 알린다. */
    public void start(Player player, Trigger trigger, List<String> args) {
        // 구역은 지나갈 때마다 불리므로, 기다리는 중이거나 이미 쓴 것은 조용히 넘어간다
        boolean quiet = trigger.kind() == Kind.AREA;
        List<String> unmet = trigger.conditions().unmet(player);
        if (!unmet.isEmpty()) {
            if (!trigger.denied().isEmpty()) core.sendNotice(player, trigger.denied().replace("{reason}", String.join(", ", unmet)));
            return;
        }
        if (trigger.once() && core.hasClaimed(player, trigger.source())) {
            if (!quiet) core.sendNotice(player, "§7이미 사용했습니다. 한 번만 쓸 수 있습니다.");
            return;
        }
        long left = cooldownLeft(player, trigger);
        if (left > 0) {
            if (!quiet) core.sendNotice(player, "§7" + describe(left) + " 뒤에 다시 쓸 수 있습니다.");
            return;
        }
        Action.Context context = new Action.Context(player, trigger, args);
        for (Action action : trigger.actions()) if (refuses(action, context)) return;
        if (trigger.cooldown() > 0) startCooldown(player, trigger);
        if (!trigger.once()) {
            play(context, 0);
            return;
        }
        // 썼다는 기록을 저장한 뒤에 한다. 그러지 않으면 서버가 갑자기 꺼졌을 때 한 번 더 받을 수 있다
        Reward actions = (receiver, rewardContext) -> play(context, 0);
        core.claimOnce(player, trigger.source(), trigger.id(), new RewardSet(List.of(actions)));
    }

    /** 조건과 기다리는 시간을 보지 않고 한다. 관리자가 시험하거나 NPC와 장비에 연결할 때 쓴다. */
    public void force(Player player, Trigger trigger, List<String> args) {
        play(new Action.Context(player, trigger, args), 0);
    }

    // ==========================================
    // 다시 쓰기까지의 시간
    // ==========================================

    private ConfigurationSection cooldowns(Player player) {
        ConfigurationSection data = core.getData(player, plugin.getName());
        ConfigurationSection section = data.getConfigurationSection(COOLDOWNS);
        return section == null ? data.createSection(COOLDOWNS) : section;
    }

    private static String key(Trigger trigger) {
        return trigger.kind().key() + "." + trigger.id();
    }

    /** 남은 시간(밀리초). 재접속이나 재시작으로 없앨 수 없다. */
    private long cooldownLeft(Player player, Trigger trigger) {
        if (trigger.cooldown() == 0) return 0;
        long last = cooldowns(player).getLong(key(trigger));
        // 컴퓨터의 시계를 뒤로 돌려도 정한 시간보다 오래 기다리지는 않게 한다
        return Math.min(trigger.cooldown() * SECOND, last + trigger.cooldown() * SECOND - System.currentTimeMillis());
    }

    private void startCooldown(Player player, Trigger trigger) {
        cooldowns(player).set(key(trigger), System.currentTimeMillis());
        core.markChanged(player);
    }

    private static String describe(long millis) {
        int seconds = (int) Math.ceilDiv(millis, SECOND);
        if (seconds < MINUTE) return seconds + "초";
        if (seconds < HOUR) return seconds / MINUTE + "분 " + seconds % MINUTE + "초";
        return seconds / HOUR + "시간 " + seconds % HOUR / MINUTE + "분";
    }

    // ==========================================
    // 할 일
    // ==========================================

    private boolean refuses(Action action, Action.Context context) {
        String problem = action.problem(context);
        if (problem != null) core.sendNotice(context.player(), "§c" + problem);
        return problem != null;
    }

    private void play(Action.Context context, int from) {
        if (depth >= MAX_DEPTH) {
            plugin.getLogger().warning(name(context) + ": 트리거가 서로를 끝없이 불러서 멈췄습니다.");
            return;
        }
        depth++;
        try {
            List<Action> actions = context.trigger().actions();
            for (int i = from; i < actions.size(); i++) {
                if (actions.get(i) instanceof Action.Wait wait) {
                    playLater(context, i + 1, wait.ticks());
                    return;
                }
                if (refuses(actions.get(i), context)) return; // 기다리는 사이에 전투가 시작됐을 수 있다
                run(actions.get(i), context, i);
            }
        } finally {
            depth--;
        }
    }

    private void run(Action action, Action.Context context, int index) {
        Player player = context.player();
        Location before = player.getLocation();
        // 하나가 잘못돼도 나머지는 한다
        String what = name(context) + "의 " + (index + 1) + "번째 할 일을 하지 못했습니다. (" + player.getName() + ")";
        try {
            action.run(context);
        } catch (Action.Failure e) {
            plugin.getLogger().warning(what + " " + e.getMessage());
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, what, e);
        }
        if (context.trigger().kind() == Kind.AREA && !before.equals(player.getLocation())) onAreaMoved.accept(player);
    }

    private void playLater(Action.Context context, int next, long ticks) {
        UUID uuid = context.player().getUniqueId();
        if (waiting.getOrDefault(uuid, 0) >= MAX_WAITING) {
            plugin.getLogger().warning(name(context) + ": 기다리는 일이 너무 많아서 멈췄습니다. (" + context.player().getName() + ")");
            return;
        }
        waiting.merge(uuid, 1, Integer::sum);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            waiting.computeIfPresent(uuid, (key, count) -> count == 1 ? null : count - 1);
            // 나갔다 다시 들어온 유저는 isOnline이 true여도 다른 객체라서, 예전 객체에 준 아이템은 사라진다
            if (Bukkit.getPlayer(uuid) == context.player()) play(context, next);
        }, ticks);
    }

    private static String name(Action.Context context) {
        return context.trigger().kind().label() + " 트리거 " + context.trigger().id();
    }
}
