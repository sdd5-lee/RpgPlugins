package org.rpg.rpgItem.link;

import org.Economy.economyCorePlugin.EconomyCorePlugin;
import org.bukkit.entity.Player;

/** EconomyCorePlugin의 클래스를 쓰므로 그 플러그인이 있을 때만 만든다. */
public final class EconomyMoney implements Money {

    @Override
    public boolean pay(Player player, long amount) {
        return EconomyCorePlugin.getInstance().getEconomyManager().processPayment(player, amount, "장비 제작");
    }

    @Override
    public void give(Player player, long amount) {
        EconomyCorePlugin.getInstance().getEconomyManager().deposit(player.getUniqueId(), amount);
    }
}
