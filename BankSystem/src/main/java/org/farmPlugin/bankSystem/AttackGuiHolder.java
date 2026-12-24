package org.farmPlugin.bankSystem;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

/**
 * 공격 대상 선택 GUI임을 식별하기 위한 마커 홀더.
 * viewer(GUI를 보고 있는 플레이어)의 UUID를 들고 있어 리스너에서 상태를 조회할 때 사용합니다.
 */
public class AttackGuiHolder implements InventoryHolder {

    private final UUID viewerUuid;
    private Inventory inventory;

    public AttackGuiHolder(UUID viewerUuid) {
        this.viewerUuid = viewerUuid;
    }

    public UUID getViewerUuid() {
        return viewerUuid;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}