package org.rpg.rpgHud.draw;

import java.util.List;

/**
 * 한 유저의 화면 아래에 그릴 것. 이전과 같으면 다시 보내지 않는다.
 *
 * @param health  보여 주지 않을 때는 null
 * @param exp     보여 주지 않을 때는 null
 * @param message 잠깐 보여 주는 안내. §로 색을 넣은 글이고, 없으면 null
 */
public record HudFrame(Health health, Exp exp, List<Buff> buffs, List<Buff> debuffs, String message) {

    /** 체력바 안쪽의 너비. {@link Health}의 너비는 0부터 이 값까지다. */
    public static final int HEALTH_WIDTH = 68;
    /** 경험치 바 안쪽의 너비. */
    public static final int EXP_WIDTH = 77;

    /**
     * @param fill   남은 체력
     * @param heal   방금 회복한 만큼 밝게 보여 줄 끝
     * @param trail  방금 잃은 만큼 하얗게 보여 줄 끝
     * @param danger 위험할 때의 색으로 칠할지
     * @param shield 보호막
     * @param number "820/1,204"
     */
    public record Health(int fill, int heal, int trail, boolean danger, int shield, String number) {
    }

    /**
     * 배고픔이 있던 자리의 경험치 바와 가운데의 레벨. 리소스팩이 없는 유저는 바닐라의 경험치 바로 보므로 글자로는 쓰지 않는다.
     *
     * @param fill   모은 경험치. 0부터 {@value #EXP_WIDTH}까지
     * @param number "45.2%" 또는 "MAX"
     */
    public record Exp(int fill, String number, String level) {
    }

    /**
     * @param shade 지난 시간만큼 위에서부터 어둡게 하는 정도. 0부터 {@value Sprites#SHADES}까지
     * @param blink 곧 끝나서 깜빡이는 순간인지
     * @param label 그림에 겹쳐 쓰는 남은 시간. 없으면 빈 글자
     */
    public record Buff(String id, String name, boolean harmful, int tier, int shade, boolean blink, String label) {
    }

    public boolean isEmpty() {
        return health == null && exp == null && buffs.isEmpty() && debuffs.isEmpty() && message == null;
    }
}
