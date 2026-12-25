package org.rpg.rpgItem.content;

/**
 * 제작하는 곳.
 *
 * @param exchange 조각 교환처럼 따로 지정한 레시피만 나오는 곳. 등급별 장소 규칙을 따르지 않는다
 */
public record Forge(String name, boolean exchange) {
}
