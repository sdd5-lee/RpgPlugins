package org.Economy.utilityCore;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.List;

/** 아이템을 잃어버리지 않게 준다. */
public final class ItemGiver {

    /** 인벤토리에 넣고, 들어가지 않은 만큼 보관한다. */
    interface Mailbox {
        void give(Player player, Collection<ItemStack> items, String origin);
    }

    /** RpgCore가 없으면 null. */
    private static Mailbox mailbox;

    private ItemGiver() {
    }

    static void setMailbox(Mailbox mailbox) {
        ItemGiver.mailbox = mailbox;
    }

    /**
     * 인벤토리에 넣고, 들어가지 않은 만큼 RpgCore의 보관함에 넣는다. 보관함에 넣은 것은 RpgCore가 유저에게 알린다.
     *
     * @param origin 보관함에 보여 줄 받은 곳
     * @return RpgCore가 없어서 발밑에 떨어뜨린 것이 있으면 true
     */
    public static boolean give(Player player, ItemStack item, String origin) {
        if (mailbox == null) return giveOrDrop(player, item);
        mailbox.give(player, List.of(item), origin);
        return false;
    }

    /** 인벤토리에 넣고, 들어가지 않은 만큼만 발밑에 떨어뜨린다. 떨어뜨린 것이 있으면 true. */
    public static boolean giveOrDrop(Player player, ItemStack item) {
        // 죽어 있을 때 인벤토리에 넣으면 부활하면서 비워지므로 바로 떨어뜨린다
        Collection<ItemStack> left = player.isDead() ? List.of(item.clone()) : player.getInventory().addItem(item.clone()).values();
        left.forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
        return !left.isEmpty();
    }
}
