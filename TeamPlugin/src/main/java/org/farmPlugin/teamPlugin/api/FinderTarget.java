package org.farmPlugin.teamPlugin.api;

import org.bukkit.Material;

/**
 * 파티 찾기의 모집 목적.
 *
 * @param minSize 고를 수 있는 가장 적은 인원
 */
public record FinderTarget(String id, String name, Material icon, int minSize) {

    /** 명령어에 쓰는 이름. 띄어쓰기가 있으면 인자가 나뉘므로 뺀다. */
    public String commandName() {
        return name.replace(" ", "");
    }
}
