package org.rpg.rpgCore.core;

import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 보관함의 한 칸. 저장된 글자를 그대로 가지고 있어서, 읽지 못하는 아이템도 원본이 남는다. */
public final class Mail {

    private final String encoded;
    private final String origin;
    private final long time;
    private ItemStack item;
    private boolean decoded;

    Mail(String encoded, String origin, long time) {
        this.encoded = encoded;
        this.origin = origin;
        this.time = time;
    }

    static Mail of(ItemStack item, String origin, long time) {
        return new Mail(ItemCodec.encode(item), origin, time);
    }

    String encoded() {
        return encoded;
    }

    /** 받은 곳. */
    public String origin() {
        return origin;
    }

    /** 받은 때(밀리초). */
    public long time() {
        return time;
    }

    /** 새로 복사한 아이템. 읽을 수 없으면 null. 메인 스레드에서만 부른다. */
    public ItemStack item(Logger logger) {
        if (!decoded) {
            decoded = true;
            try {
                item = ItemCodec.decode(encoded);
            } catch (IOException e) {
                logger.log(Level.SEVERE, "보관함의 아이템을 읽지 못해 원본을 그대로 남깁니다. 받은 곳: " + origin, e);
            }
        }
        return item == null ? null : item.clone();
    }
}
