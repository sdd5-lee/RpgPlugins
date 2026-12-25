package org.rpg.rpgMob.effect;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** 이펙트가 잠시 세워 두는 디스플레이와, 시간에 따라 움직이는 일. */
final class Props {

    private static final Display.Brightness BRIGHT = new Display.Brightness(15, 15);
    /** 유저의 화면에 나타난 다음 움직여야 처음 모습부터 이어진다. */
    private static final int SHOW_TICKS = 2;

    private final Plugin plugin;
    private final Set<Display> standing = new HashSet<>();

    Props(Plugin plugin) {
        this.plugin = plugin;
    }

    <T extends Display> T place(Class<T> type, Location location, Consumer<T> setup) {
        Location still = location.clone();
        still.setYaw(0);
        still.setPitch(0);
        T display = still.getWorld().spawn(still, type, each -> {
            each.setPersistent(false);
            each.setBrightness(BRIGHT);
            setup.accept(each);
        });
        standing.add(display);
        return display;
    }

    /** 단색 네모. {@link Quads} */
    TextDisplay placeQuad(Location location, Color color, Transformation shape) {
        return place(TextDisplay.class, location, each -> {
            each.setText(Quads.BLANK);
            each.setDefaultBackground(false);
            each.setBackgroundColor(color);
            each.setTransformation(shape);
        });
    }

    /** {@code ticks} 동안 부드럽게 바꾼다. */
    void move(Display display, Transformation to, int ticks) {
        if (!display.isValid()) return;
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(to);
    }

    /** 방금 놓은 것을 {@code ticks} 동안 옮긴다. */
    void flyNew(Display display, Location to, int ticks) {
        display.setTeleportDuration(Math.clamp(ticks - SHOW_TICKS, 1, 59));
        later(SHOW_TICKS, () -> {
            if (display.isValid()) display.teleport(to);
        });
    }

    /** 방금 놓은 것을 바꾼다. */
    void moveNew(Display display, Transformation to, int ticks) {
        moveNew(display, to, ticks, SHOW_TICKS);
    }

    /** @param wait 바꾸기 전에 기다리는 틱. 한꺼번에 많이 놓을 때는 길게 잡아야 느린 컴퓨터에서도 처음부터 이어진다 */
    void moveNew(Display display, Transformation to, int ticks, int wait) {
        later(wait, () -> move(display, to, Math.max(1, ticks - wait)));
    }

    /** 방금 놓은 네모의 모양과 색을 바꾼다. */
    void moveNew(TextDisplay quad, Transformation to, Color color, int ticks) {
        later(SHOW_TICKS, () -> {
            quad.setBackgroundColor(color);
            move(quad, to, Math.max(1, ticks - SHOW_TICKS));
        });
    }

    void remove(Display display) {
        standing.remove(display);
        display.remove();
    }

    void removeAll(List<? extends Display> displays) {
        List.copyOf(displays).forEach(this::remove);
    }

    void later(int ticks, Runnable action) {
        plugin.getServer().getScheduler().runTaskLater(plugin, action, Math.max(1, ticks));
    }

    /** 지금부터 {@code ticks}번, 매 틱 한 번씩 0부터 센 수를 넘긴다. */
    void every(int ticks, IntConsumer frame) {
        new BukkitRunnable() {
            private int time;

            @Override
            public void run() {
                frame.accept(time);
                if (++time >= ticks) cancel();
            }
        }.runTaskTimer(plugin, 0, 1);
    }

    /** 플러그인이 꺼질 때 남은 것을 치운다. */
    void clear() {
        standing.forEach(Display::remove);
        standing.clear();
    }
}
