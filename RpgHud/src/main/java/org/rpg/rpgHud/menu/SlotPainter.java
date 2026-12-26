package org.rpg.rpgHud.menu;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 유저의 화면에서만 인벤토리 칸에 아이템이 있는 것처럼 보이게 한다. 서버의 칸은 비어 있으므로 꺼내거나 떨어뜨릴 수 없다.
 * API에 없는 기능이라 Paper의 클래스를 이름으로 찾아 쓴다. 쓸 수 없으면 아이템이 보이지 않을 뿐, 칸을 누르는 것은 그대로 된다.
 */
final class SlotPainter {

    private static final String GAME = "net.minecraft.network.protocol.";

    private final Logger logger;
    private Method toMinecraft;
    private Constructor<?> packet;
    private boolean broken;

    SlotPainter(Logger logger) {
        this.logger = logger;
        try {
            toMinecraft = Class.forName(Bukkit.getServer().getClass().getPackageName() + ".inventory.CraftItemStack").getMethod("asNMSCopy", ItemStack.class);
            packet = Class.forName(GAME + "game.ClientboundContainerSetSlotPacket")
                    .getConstructor(int.class, int.class, int.class, toMinecraft.getReturnType());
        } catch (ReflectiveOperationException e) {
            fail(e);
        }
    }

    /** @param item null이면 빈 칸 */
    void send(Player player, int slot, ItemStack item) {
        if (broken) return;
        try {
            Object handle = player.getClass().getMethod("getHandle").invoke(player);
            Object menu = handle.getClass().getField("inventoryMenu").get(handle);
            Object connection = handle.getClass().getField("connection").get(handle);
            if (connection == null) return;
            // 번호가 서버와 다르면 다음 클릭 때 클라이언트의 인벤토리 전체를 다시 보내게 된다
            int state = (int) menu.getClass().getMethod("getStateId").invoke(menu);
            connection.getClass().getMethod("send", Class.forName(GAME + "Packet"))
                    .invoke(connection, packet.newInstance(0, state, slot, toMinecraft.invoke(null, item)));
        } catch (ReflectiveOperationException e) {
            fail(e);
        }
    }

    private void fail(ReflectiveOperationException e) {
        broken = true;
        logger.log(Level.INFO, "이 서버에서는 인벤토리의 메뉴 버튼에 설명을 보여 줄 수 없습니다. 버튼은 그대로 쓸 수 있습니다: " + e);
    }
}
