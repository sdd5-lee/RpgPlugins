package org.rpg.rpgHud.view;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.rpg.rpgHud.draw.HudPainter;
import org.rpg.rpgStat.api.BuffView;

import java.util.List;
import java.util.StringJoiner;

/** 버프나 디버프가 새로 걸린 순간을 글, 소리, 파티클로 알린다. */
public final class BuffNotice {

    private static final int SECOND = 20;
    private static final int POINTS = 16;
    private static final double RADIUS = 0.7;
    private static final Particle.DustOptions GOOD = new Particle.DustOptions(Color.fromRGB(110, 230, 120), 1);
    private static final Particle.DustOptions BAD = new Particle.DustOptions(Color.fromRGB(210, 50, 70), 1);

    private final Screen screen;

    public BuffNotice(Screen screen) {
        this.screen = screen;
    }

    /** @return 화면 아래에 보여 줄 글. 예: "▲ 괴력 II 60초" */
    String show(Player player, List<BuffView> gained) {
        StringJoiner text = new StringJoiner("  ");
        for (BuffView buff : gained) {
            String color = buff.harmful() ? "§c" : "§a";
            String icon = screen.icon(player, buff.id(), buff.harmful());
            text.add(color + (buff.harmful() ? "▼" : "▲") + (icon.isEmpty() ? "" : icon + color) + " "
                    + buff.displayName() + HudPainter.tier(buff.tier()) + " §7" + Math.ceilDiv(buff.remainingTicks(), SECOND) + "초");
        }
        boolean harmful = gained.stream().anyMatch(BuffView::harmful);
        if (harmful) player.playSound(player, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.5f, 1.4f);
        else player.playSound(player, Sound.BLOCK_BEACON_POWER_SELECT, 0.5f, 1.6f);
        ring(player, harmful ? BAD : GOOD, harmful ? 1.9 : 0.1);
        return text.toString();
    }

    /** 버프는 발밑에서, 디버프는 머리에서 도는 고리. */
    private static void ring(Player player, Particle.DustOptions color, double height) {
        for (int i = 0; i < POINTS; i++) {
            double angle = 2 * Math.PI * i / POINTS;
            Location point = player.getLocation().add(Math.cos(angle) * RADIUS, height + 0.02 * i, Math.sin(angle) * RADIUS);
            player.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, color);
        }
    }
}
