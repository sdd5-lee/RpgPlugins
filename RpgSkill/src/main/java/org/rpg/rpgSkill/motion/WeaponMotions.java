package org.rpg.rpgSkill.motion;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 기본 공격의 움직임. 직업마다 쓰는 무기가 정해져 있어 무기 종류로 고른다.
 * 전사는 세 번 이어 베고, 수호자는 창으로 찌르거나 방패로 밀치고, 사제는 내려치고, 궁수와 마법사는 쏘는 순간을 그린다.
 */
public final class WeaponMotions {

    public static final Color BOLT = Color.fromRGB(0xA56BFF);
    public static final Color ARROW = Color.fromRGB(0x7BEB6B);
    private static final Color SWORD = Color.fromRGB(0xFF6A3D);
    private static final Color SPEAR = Color.fromRGB(0x5AB4FF);
    private static final Color MACE = Color.fromRGB(0xFFD25A);
    /** 이보다 오래 쉬면 첫 동작부터 다시 시작한다(틱). */
    private static final int COMBO_BREAK = 50;

    private record Combo(int step, int at) {
    }

    private final Motion motion;
    private final Map<UUID, Combo> combos = new HashMap<>();

    public WeaponMotions(Motion motion) {
        this.motion = motion;
    }

    public void forget(Player player) {
        combos.remove(player.getUniqueId());
    }

    private int nextStep(Player player, int now) {
        Combo last = combos.get(player.getUniqueId());
        int step = last == null || now - last.at > COMBO_BREAK ? 0 : (last.step + 1) % 3;
        combos.put(player.getUniqueId(), new Combo(step, now));
        return step;
    }

    /**
     * 직접 때리는 무기를 휘두른 순간.
     *
     * @param now 1틱마다 1씩 늘어나는 시각
     */
    public void swing(Player player, String weaponType, int now) {
        int step = nextStep(player, now);
        switch (weaponType) {
            case "spear" -> {
                motion.thrust(player, step == 2 ? 4.5 : 3.5, SPEAR);
                if (step == 2) motion.slash(player, 3, 150, 0, true, SPEAR, 3);
                sound(player, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.5f);
            }
            case "shield" -> {
                motion.push(player, step == 2 ? 2.6 : 1.8, SPEAR);
                if (step == 2) motion.shockwave(front(player, 2), 1.8, SPEAR);
                sound(player, Sound.ITEM_SHIELD_BLOCK, step == 2 ? 0.6f : 0.8f);
            }
            case "mace" -> {
                motion.slash(player, 2.6, 130, step == 1 ? -60 : -90, false, MACE, 3);
                if (step == 2) motion.shockwave(front(player, 2), 2, MACE);
                sound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f);
            }
            // 큰 무기는 천천히 넓게 벤다
            case "greatsword", "axe" -> {
                if (step == 2) motion.slash(player, 3.2, 130, -90, false, SWORD, 4);
                else motion.slash(player, 3.2, 170, step == 0 ? 35 : -35, step == 0, SWORD, 4);
                sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f);
            }
            default -> {
                if (step == 2) motion.slash(player, 3, 175, 0, true, SWORD, 3);
                else motion.slash(player, 2.7, 140, step == 0 ? 40 : -40, step == 0, SWORD, 2);
                sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.3f);
            }
        }
    }

    /** 화살이나 마법 구슬을 쏜 순간. 손 앞에 고리가 퍼진다. */
    public void shoot(Player player, Color color) {
        Vector forward = player.getEyeLocation().getDirection();
        Location hand = player.getEyeLocation().subtract(0, 0.35, 0).add(forward.clone().multiply(1.3));
        motion.hoop(hand, forward, 0.15, 0.9, 16, color, 8);
        motion.hoop(hand, forward, 0.6, 0.2, 8, Motion.bright(color), 6);
    }

    /** 구슬이나 화살이 닿은 자리. */
    public void impact(Location at, Vector forward, Color color) {
        motion.spark(at, 1.2, color);
        motion.hoop(at, forward, 0.1, 1.1, 14, color, 7);
    }

    private static Location front(Player player, double distance) {
        double yaw = Math.toRadians(player.getLocation().getYaw());
        return player.getLocation().add(-Math.sin(yaw) * distance, 0, Math.cos(yaw) * distance);
    }

    private static void sound(Player player, Sound sound, float pitch) {
        player.getWorld().playSound(player.getLocation(), sound, SoundCategory.PLAYERS, 0.35f, pitch);
    }
}
