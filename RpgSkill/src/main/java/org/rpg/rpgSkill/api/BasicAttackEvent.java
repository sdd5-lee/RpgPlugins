package org.rpg.rpgSkill.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * 유저의 좌클릭 기본 공격이 나가기 직전에 불린다. 활의 화살, 지팡이의 마법 구슬, 직접 때리는 무기의 움직임이 모두 해당한다.
 * 취소하면 쏘지 않는다. 직접 때리는 피해는 바닐라의 피해 이벤트에서 막는다.
 */
public class BasicAttackEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String weaponType;
    private boolean cancelled;

    public BasicAttackEvent(Player player, String weaponType) {
        super(player);
        this.weaponType = weaponType;
    }

    /** RpgItem의 무기 종류. 예: "staff" */
    public String getWeaponType() {
        return weaponType;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
