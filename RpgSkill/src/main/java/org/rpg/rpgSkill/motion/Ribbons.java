package org.rpg.rpgSkill.motion;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 잠깐 나왔다 가늘어지며 사라지는 반투명한 띠. 글자 디스플레이의 배경을 단색 네모로 쓰므로 리소스팩이 없어도 보인다.
 * 빈칸 하나의 배경은 너비 0.125, 높이 0.25블록이고 가운데가 살짝 오른쪽에 있다.
 */
final class Ribbons {

    private static final float WIDTH = 0.125f;
    private static final float HEIGHT = 0.25f;
    private static final float CENTER_X = 0.0125f;
    private static final Display.Brightness BRIGHT = new Display.Brightness(15, 15);
    /** 한꺼번에 떠 있는 띠의 한도. 넘으면 점만 그린다. */
    private static final int MOST = 500;
    private static final int ALPHA = 165;

    /**
     * 띠의 자리. 기준 위치에서 잰다.
     *
     * @param along 긴 쪽의 방향
     * @param out   넓은 쪽의 방향. along과 수직이다
     */
    record Shape(Vector center, Vector along, Vector out, double length, double width) {
    }

    private final Plugin plugin;
    private final Set<TextDisplay> standing = new HashSet<>();

    Ribbons(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 띠 하나를 from 모양으로 놓고 ticks 동안 to 모양으로 바꾼 뒤 지운다.
     *
     * @param bothSides 뒤에서도 보이게 할지. 한 장은 앞에서만 보인다
     */
    void draw(Location base, Shape from, Shape to, Color color, boolean bothSides, int ticks) {
        if (standing.size() >= MOST) return;
        Location still = base.clone();
        still.setYaw(0);
        still.setPitch(0);
        for (int face = 0; face < (bothSides ? 2 : 1); face++) {
            boolean back = face == 1;
            TextDisplay display = still.getWorld().spawn(still, TextDisplay.class, each -> {
                each.setPersistent(false);
                each.setBrightness(BRIGHT);
                each.setText(" ");
                each.setDefaultBackground(false);
                each.setBackgroundColor(color.setAlpha(ALPHA));
                each.setTransformation(transform(from, back));
            });
            standing.add(display);
            // 클라이언트가 처음 모양을 받은 뒤에 바꿔야 부드럽게 이어진다
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!display.isValid()) return;
                display.setInterpolationDelay(0);
                display.setInterpolationDuration(ticks);
                display.setTransformation(transform(to, back));
            }, 2);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                standing.remove(display);
                display.remove();
            }, 2 + ticks);
        }
    }

    private static Transformation transform(Shape shape, boolean back) {
        Vector3f x = shape.along.toVector3f().normalize();
        Vector3f y = shape.out.toVector3f().normalize();
        if (back) x.negate();
        Quaternionf rotation = new Quaternionf().setFromNormalized(new Matrix3f(x, y, new Vector3f(x).cross(y)));
        float wide = (float) shape.length / WIDTH;
        Vector3f middle = rotation.transform(new Vector3f(CENTER_X * wide, (float) shape.width / 2, 0));
        return new Transformation(shape.center.toVector3f().sub(middle), rotation, new Vector3f(wide, (float) shape.width / HEIGHT, 1), new Quaternionf());
    }

    /** 서버가 꺼질 때 남은 것을 치운다. */
    void clear() {
        List.copyOf(standing).forEach(TextDisplay::remove);
        standing.clear();
    }
}
