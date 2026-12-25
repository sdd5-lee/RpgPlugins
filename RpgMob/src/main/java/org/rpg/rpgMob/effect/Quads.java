package org.rpg.rpgMob.effect;

import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 글자 디스플레이의 배경을 단색 네모로 쓴다. 리소스팩 없이 반투명한 면을 그리는 방법이다.
 * 빈칸 하나의 배경은 너비 0.125, 높이 0.25블록이고 가운데가 살짝 오른쪽 위에 있다.
 */
final class Quads {

    static final String BLANK = " ";
    private static final float WIDTH = 0.125f;
    private static final float HEIGHT = 0.25f;
    private static final float CENTER_X = 0.0125f;

    private Quads() {
    }

    /** 바닥에 누워 위에서 보이고, 세로가 {@code yaw}를 향하는 방향. */
    static Quaternionf flat(float yaw) {
        return new Quaternionf().rotateY((float) Math.toRadians(180 - yaw)).rotateX((float) (-Math.PI / 2));
    }

    /** 가운데가 {@code center}에 오는 네모. */
    static Transformation centered(Vector3f center, Quaternionf rotation, double width, double height) {
        float x = (float) width / WIDTH;
        float y = (float) height / HEIGHT;
        Vector3f middle = rotation.transform(new Vector3f(CENTER_X * x, (float) height / 2, 0));
        return new Transformation(new Vector3f(center).sub(middle), rotation, new Vector3f(x, y, 1), new Quaternionf());
    }

    /** 크기가 0인 점. 여기서 시작해 {@link #centered}까지 자라게 한다. */
    static Transformation point(Vector3f center, Quaternionf rotation) {
        return new Transformation(center, rotation, new Vector3f(0, 0, 1), new Quaternionf());
    }
}
