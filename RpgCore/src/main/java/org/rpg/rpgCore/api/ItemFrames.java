package org.rpg.rpgCore.api;

/**
 * 장비 설명창의 테두리를 등급마다 다르게 할지. 테두리의 이름({@code rpghud:등급})은 아이템에 새겨지고 그림은 리소스팩에 있어서,
 * 리소스팩이 없는 유저가 보면 설명창이 깨져 보인다. 그래서 모두가 리소스팩을 받는 서버에서만 RpgHud가 켠다.
 */
public final class ItemFrames {

    private static boolean enabled;

    private ItemFrames() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void set(boolean next) {
        enabled = next;
    }
}
