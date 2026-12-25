package org.rpg.rpgItem.craft;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

/** 아이템을 글자로 바꾼다. EconomyShop의 shop.yml과 같은 방식이다. */
final class ItemBase64 {

    private ItemBase64() {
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

    /** @throws IllegalArgumentException 읽을 수 없으면 */
    static ItemStack decode(String text) {
        try (BukkitObjectInputStream in = new BukkitObjectInputStream(new ByteArrayInputStream(Base64.getMimeDecoder().decode(text)))) {
            return (ItemStack) in.readObject();
        } catch (IOException | ClassNotFoundException | RuntimeException e) {
            throw new IllegalArgumentException("base64 아이템을 읽을 수 없습니다", e);
        }
    }
}
