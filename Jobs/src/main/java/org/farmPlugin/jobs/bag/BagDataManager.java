package org.farmPlugin.jobs.bag;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import java.util.Base64;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public class BagDataManager {
    private final JavaPlugin plugin;
    private File dataFile;
    private FileConfiguration dataConfig;

    public BagDataManager(JavaPlugin plugin) {
        this.plugin = plugin;
        setupDataFile();
    }

    // 파일 초기화
    private void setupDataFile() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdir();
        }
        dataFile = new File(plugin.getDataFolder(), "bags.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "가방 데이터 파일을 생성할 수 없습니다!", e);
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    // 덮어쓸 loadAllBags() 메서드
    public void loadAllBags() {
        if (dataConfig.getConfigurationSection("bags") == null) return;

        for (String uuidStr : dataConfig.getConfigurationSection("bags").getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);

                // 1. 사이즈 로드 및 인벤토리 재생성 (이전 단계에서 적용한 로직)
                int loadedSize = dataConfig.getInt("bags." + uuidStr + ".size", 9);
                serverBag bag = serverBag.getBagByUUID(uuid);
                bag.setSizeAndRebuild(loadedSize);

                // 2. Base64 문자열을 불러와서 아이템 배열로 복구
                String base64Items = dataConfig.getString("bags." + uuidStr + ".items_base64");

                if (base64Items != null && !base64Items.isEmpty()) {
                    ItemStack[] contents = itemStackArrayFromBase64(base64Items);

                    // 크기 충돌 방지를 위해 안전하게 하나씩 넣기
                    for (int i = 0; i < contents.length; i++) {
                        if (i < bag.getInventory().getSize()) {
                            bag.getInventory().setItem(i, contents[i]);
                        }
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("가방 데이터 로드 중 오류 발생: " + uuidStr);
                e.printStackTrace(); // 디버깅용 로그
            }
        }
    }

    // 덮어쓸 saveAllBags() 메서드
    public void saveAllBags() {
        for (Map.Entry<UUID, serverBag> entry : serverBag.getAllBags().entrySet()) {
            String uuidPath = "bags." + entry.getKey().toString();

            // 1. 현재 가방 사이즈 저장
            dataConfig.set(uuidPath + ".size", entry.getValue().getSize());

            // 2. 아이템 배열을 Base64 문자열로 변환하여 저장 ★
            String encodedItems = itemStackArrayToBase64(entry.getValue().getInventory().getContents());
            dataConfig.set(uuidPath + ".items_base64", encodedItems);

            // (선택) 이전 방식의 데이터가 남아있다면 충돌 방지를 위해 삭제
            dataConfig.set(uuidPath + ".items", null);
        }
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "가방 데이터를 저장할 수 없습니다!", e);
        }
    }

    private String itemStackArrayToBase64(ItemStack[] items) {
        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            BukkitObjectOutputStream dataOutput = new BukkitObjectOutputStream(outputStream);

            dataOutput.writeInt(items.length); // 배열 크기 저장
            for (ItemStack item : items) {
                dataOutput.writeObject(item);  // 아이템 하나씩 저장 (NBT 포함)
            }
            dataOutput.close();
            return Base64.getMimeEncoder().encodeToString(outputStream.toByteArray());
        } catch (Exception e) {
            plugin.getLogger().warning("아이템 저장 중 오류 발생!");
            return "";
        }
    }

    // Base64 문자열을 다시 아이템 배열로 복구
    private ItemStack[] itemStackArrayFromBase64(String data) {
        try {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(Base64.getMimeDecoder().decode(data));
            BukkitObjectInputStream dataInput = new BukkitObjectInputStream(inputStream);

            ItemStack[] items = new ItemStack[dataInput.readInt()];
            for (int i = 0; i < items.length; i++) {
                items[i] = (ItemStack) dataInput.readObject();
            }
            dataInput.close();
            return items;
        } catch (Exception e) {
            plugin.getLogger().warning("아이템 로드 중 오류 발생!");
            return new ItemStack[0];
        }
    }
    // 🆕 비동기 자동저장용 메서드
    public void saveAllBagsAsync(JavaPlugin plugin) {
        // 1. 메인 스레드에서 가벼운 스냅샷만 즉시 생성 (Inventory 동시접근 방지)
        Map<UUID, ItemStack[]> contentSnapshot = new HashMap<>();
        Map<UUID, Integer> sizeSnapshot = new HashMap<>();
        for (Map.Entry<UUID, serverBag> entry : serverBag.getAllBags().entrySet()) {
            contentSnapshot.put(entry.getKey(), entry.getValue().getInventory().getContents().clone());
            sizeSnapshot.put(entry.getKey(), entry.getValue().getSize());
        }

        // 2. 무거운 Base64 인코딩 + 디스크 쓰기는 비동기로
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            for (Map.Entry<UUID, ItemStack[]> entry : contentSnapshot.entrySet()) {
                String uuidPath = "bags." + entry.getKey().toString();
                dataConfig.set(uuidPath + ".size", sizeSnapshot.get(entry.getKey()));
                String encodedItems = itemStackArrayToBase64(entry.getValue());
                dataConfig.set(uuidPath + ".items_base64", encodedItems);
                dataConfig.set(uuidPath + ".items", null);
            }
            try {
                dataConfig.save(dataFile);
            } catch (IOException e) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "[자동저장] 가방 데이터를 저장할 수 없습니다!", e);
            }
        });
    }
}