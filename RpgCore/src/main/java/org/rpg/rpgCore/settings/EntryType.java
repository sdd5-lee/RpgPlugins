package org.rpg.rpgCore.settings;

import org.bukkit.Material;

import java.util.List;

/**
 * 조건이나 보상 하나의 종류. 창에서 고를 때의 이름과 입력할 칸이다.
 *
 * @param id         설정 파일의 type
 * @param permission 이 종류를 넣거나 고치는 데 더 필요한 권한. 없으면 null
 */
public record EntryType(String id, String name, Material icon, List<Field> fields, String permission) {

    /** type을 뺀 나머지를 채팅으로 적는 칸. */
    private static final List<Field> RAW = List.of(new RawField());

    public EntryType {
        fields = List.copyOf(fields);
    }

    public static EntryType of(String id, String name, Material icon, Field... fields) {
        return new EntryType(id, name, icon, List.of(fields), null);
    }

    /** 입력할 칸을 알려 주지 않은 종류. */
    public static EntryType raw(String id) {
        return new EntryType(id, id, Material.WRITABLE_BOOK, RAW, null);
    }

    public EntryType withPermission(String permission) {
        return new EntryType(id, name, icon, fields, permission);
    }
}
