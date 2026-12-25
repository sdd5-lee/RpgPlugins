package org.rpg.rpgHud.draw;

/**
 * 리소스팩의 그림을 글자로 쓰는 방법. 글자는 줄의 어디에 놓을지 정할 수 있어서, 화면의 정해진 높이에 그림을 그릴 수 있다.
 *
 * @param texture 그림의 이름. 예: rpghud:hud/health_frame
 * @param height  화면에서의 높이(칸)
 * @param top     글이 시작하는 높이에서 아래로 몇 칸 떨어진 곳에 놓을지
 * @param columns 그림 하나에 가로로 든 글자 수
 * @param rows    세로로 든 글자 수
 */
public record Art(String texture, int height, int top, int columns, int rows) {

    private static final int BASELINE = 7;

    public Art(String texture, int height, int top) {
        this(texture, height, top, 1, 1);
    }

    /** 글꼴 파일에 적는 값. */
    int ascent() {
        return BASELINE - top;
    }

    /** 글꼴 파일은 글이 시작하는 높이보다 너무 위로 나가는 그림을 받지 않는다. */
    boolean isValid() {
        return ascent() <= height;
    }
}
