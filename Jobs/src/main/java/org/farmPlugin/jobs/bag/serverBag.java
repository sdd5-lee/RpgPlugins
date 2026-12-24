package org.farmPlugin.jobs.bag;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class serverBag implements InventoryHolder {

    private static final HashMap<UUID, serverBag> bagStorage = new HashMap<>();
    private Inventory inventory;
    private int size = 9;

    private serverBag(){
        this.inventory = Bukkit.createInventory(this, size, "가방");
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void openTo(Player player){
        player.openInventory(inventory);
    }

    public static serverBag getBag(Player player) {
        return getBagByUUID(player.getUniqueId());
    }

    public static serverBag getBagByUUID(UUID uuid) {
        if (!bagStorage.containsKey(uuid)) {
            bagStorage.put(uuid, new serverBag());
        }
        return bagStorage.get(uuid);
    }

    // 현재 가방 사이즈 반환
    public int getSize() {
        return size;
    }

    // 가방 사이즈를 9칸 늘리고 기존 아이템을 새 인벤토리에 옮겨 담음
    public void expandBag() {
        if (this.size > 45) return;

        int newSize = this.size + 9;
        Inventory newInventory = Bukkit.createInventory(this, newSize, "가방");
        newInventory.setContents(this.inventory.getContents()); // 기존 아이템 복사

        this.inventory = newInventory;
        this.size = newSize;
    }

    // 서버 시작 시 YML에서 저장된 사이즈를 불러와 인벤토리를 재구성할 때 사용
    public void setSizeAndRebuild(int loadedSize) {
        this.size = loadedSize;
        this.inventory = Bukkit.createInventory(this, this.size, "가방");
    }

    public static Map<UUID, serverBag> getAllBags() {
        return bagStorage;
    }
}