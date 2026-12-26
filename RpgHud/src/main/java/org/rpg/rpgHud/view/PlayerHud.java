package org.rpg.rpgHud.view;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.rpg.rpgHud.HudSettings;
import org.rpg.rpgHud.draw.HudFrame;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** 화면 아래의 내 체력, 버프, 안내. 액션바 한 줄에 함께 그린다. */
public final class PlayerHud {

    /** 부르는 간격. */
    public static final int PERIOD = 2;
    /** 액션바는 2초 뒤부터 흐려지므로 바뀐 것이 없어도 그 전에 다시 보낸다. */
    private static final int KEEP_TICKS = 30;
    private static final int MESSAGE_TICKS = 40;
    private static final double DANGER = 0.25;
    private static final int DANGER_SPEED = 10;

    private final RpgStatApi stats;
    private final Screen screen;
    private final BuffNotice notice;
    private final ExpBar exp;
    private final Map<UUID, View> views = new HashMap<>();
    private HudSettings settings;
    private long time;

    /** 한 유저의 화면. */
    private static final class View {
        private final HealthTrail trail = new HealthTrail(1);
        /** 걸린 순서대로. 자리가 바뀌지 않아야 알아보기 쉽다. */
        private final Map<String, BuffTimer> buffs = new LinkedHashMap<>();
        private boolean started;
        private String message;
        private long messageUntil;
        private HudFrame sent;
        private boolean sentPack;
        private long sentAt;
    }

    public PlayerHud(RpgStatApi stats, Screen screen, BuffNotice notice, ExpBar exp, HudSettings settings) {
        this.stats = stats;
        this.screen = screen;
        this.notice = notice;
        this.exp = exp;
        this.settings = settings;
    }

    public void configure(HudSettings settings) {
        this.settings = settings;
    }

    public void forget(Player player) {
        views.remove(player.getUniqueId());
    }

    /** 체력바 위에 잠깐 보여 준다. */
    public void message(Player player, String text) {
        View view = view(player);
        view.message = text;
        view.messageUntil = time + MESSAGE_TICKS;
        draw(player, view);
    }

    public void tick() {
        time += PERIOD;
        for (Player player : Bukkit.getOnlinePlayers()) {
            View view = view(player);
            updateBuffs(player, view);
            updateHealth(player, view);
            draw(player, view);
        }
    }

    private View view(Player player) {
        return views.computeIfAbsent(player.getUniqueId(), id -> new View());
    }

    private void updateBuffs(Player player, View view) {
        List<BuffView> now = stats.getBuffs(player);
        view.buffs.keySet().retainAll(now.stream().map(BuffView::id).collect(Collectors.toSet()));
        List<BuffView> gained = new ArrayList<>();
        for (BuffView buff : now) {
            if (view.buffs.computeIfAbsent(buff.id(), id -> new BuffTimer()).update(buff) && !buff.persistent()) gained.add(buff);
        }
        // 접속하기 전부터 걸려 있던 것은 알리지 않는다
        if (view.started && settings.buffNotice() && !gained.isEmpty()) {
            view.message = notice.show(player, gained);
            view.messageUntil = time + MESSAGE_TICKS;
        }
        view.started = true;
    }

    private void updateHealth(Player player, View view) {
        double ratio = Math.clamp(player.getHealth() / maxHealth(player), 0, 1);
        if (player.isDead()) view.trail.reset(1); // 부활하면 가득 찬 채로 시작한다
        else view.trail.update(ratio);
    }

    private void draw(Player player, View view) {
        if (time >= view.messageUntil) view.message = null;
        HudFrame frame = frame(player, view);
        boolean pack = screen.hasPack(player);
        boolean changed = !frame.equals(view.sent) || pack != view.sentPack;
        if (!changed && (frame.isEmpty() || time - view.sentAt < KEEP_TICKS)) return;
        if (frame.isEmpty() && (view.sent == null || view.sent.isEmpty())) return;
        view.sent = frame;
        view.sentPack = pack;
        view.sentAt = time;
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, frame.isEmpty() ? new TextComponent("") : screen.paint(player, frame));
    }

    private HudFrame frame(Player player, View view) {
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return new HudFrame(null, null, List.of(), List.of(), view.message);
        List<HudFrame.Buff> buffs = new ArrayList<>();
        List<HudFrame.Buff> debuffs = new ArrayList<>();
        if (settings.buffIcons() && !view.buffs.isEmpty()) {
            Map<String, BuffView> now = stats.getBuffs(player).stream().collect(Collectors.toMap(BuffView::id, buff -> buff));
            view.buffs.forEach((id, timer) -> {
                BuffView buff = now.get(id);
                if (buff != null) (buff.harmful() ? debuffs : buffs).add(timer.frame(buff, time));
            });
        }
        boolean bars = player.getGameMode() != GameMode.CREATIVE;
        return new HudFrame(bars && settings.playerBar() ? health(player, view) : null, bars && settings.expBar() ? exp.frame(player) : null,
                buffs, debuffs, view.message);
    }

    private HudFrame.Health health(Player player, View view) {
        double max = maxHealth(player);
        double shield = stats.getShield(player) + player.getAbsorptionAmount();
        boolean danger = player.getHealth() / max <= DANGER && time / DANGER_SPEED % 2 == 0;
        return new HudFrame.Health(width(view.trail.fill()), width(view.trail.heal()), width(view.trail.trail()), danger,
                width(Math.min(1, shield / max)), number(player.getHealth()) + "/" + number(max));
    }

    /** 조금이라도 남았으면 한 칸은 보인다. */
    private static int width(double ratio) {
        return (int) Math.ceil(ratio * HudFrame.HEALTH_WIDTH - 1e-6);
    }

    /** 1보다 적게 남아도 0으로 보이지 않게 올린다. */
    static String number(double value) {
        return String.format("%,d", (long) Math.ceil(value - 1e-6));
    }

    static double maxHealth(LivingEntity entity) {
        return entity.getAttribute(Attribute.MAX_HEALTH).getValue();
    }
}
