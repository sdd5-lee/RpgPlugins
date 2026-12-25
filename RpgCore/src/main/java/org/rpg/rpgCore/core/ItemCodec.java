package org.rpg.rpgCore.core;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

/** 아이템을 글자로 바꾼다. 아이템 하나가 깨져도 파일 전체를 읽지 못하는 일이 없도록 따로 저장한다. */
final class ItemCodec {

    private ItemCodec() {
    }

    static String encode(ItemStack item) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (BukkitObjectOutputStream out = new BukkitObjectOutputStream(bytes)) {
            out.writeObject(item);
        } catch (IOException e) {
            throw new IllegalStateException("아이템을 저장할 수 없습니다: " + item.getType(), e);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    static ItemStack decode(String text) throws IOException {
        try (BukkitObjectInputStream in = new BukkitObjectInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(text)))) {
            if (in.readObject() instanceof ItemStack item) return item;
            throw new IOException("아이템이 아닙니다");
        } catch (ClassNotFoundException | RuntimeException e) {
            throw new IOException("아이템을 읽을 수 없습니다", e);
        }
    }
}
