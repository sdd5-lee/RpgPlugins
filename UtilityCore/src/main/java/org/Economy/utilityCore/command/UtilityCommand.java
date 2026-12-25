package org.Economy.utilityCore.command;

import org.Economy.utilityCore.ItemGiver;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;

public class UtilityCommand implements CommandExecutor {

    private final JavaPlugin plugin;

    public UtilityCommand(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        // 1. 보호권 지급 명령어
        if (label.equalsIgnoreCase("보호권지급")) {
            if (sender instanceof Player) {
                Player player = (Player) sender;
                ItemGiver.give(player, createProtectTicket());
                player.sendMessage("§a[알림] 인벤토리 보호권을 지급받았습니다.");
                return true;
            }
        }

        // 2. 부활 스폰 좌표 설정 명령어
        if (label.equalsIgnoreCase("스폰설정")) {
            if (sender instanceof Player) {
                Player player = (Player) sender;
                Location loc = player.getLocation();

                plugin.getConfig().set("spawn.world", loc.getWorld().getName());
                plugin.getConfig().set("spawn.x", loc.getX());
                plugin.getConfig().set("spawn.y", loc.getY());
                plugin.getConfig().set("spawn.z", loc.getZ());
                plugin.getConfig().set("spawn.yaw", loc.getYaw());
                plugin.getConfig().set("spawn.pitch", loc.getPitch());
                plugin.saveConfig();

                player.sendMessage("§a[알림] 현재 서 있는 위치가 전체 유저의 부활 스폰으로 설정되었습니다!");
                return true;
            }
        }

        // 2-1. 고정 부활 온/오프 토글 명령어 (미니게임 등에서 임시로 끄기 위함)
        if (label.equalsIgnoreCase("고정부활설정")) {
            if (args.length == 0) {
                boolean current = plugin.getConfig().getBoolean("spawn.enabled", true);
                sender.sendMessage("§b[알림] 현재 고정 부활 상태: " + (current ? "§a켜짐" : "§c꺼짐"));
                sender.sendMessage("§7사용법: /고정부활설정 [켜기|끄기]");
                return true;
            }

            if (args[0].equals("켜기")) {
                plugin.getConfig().set("spawn.enabled", true);
                plugin.saveConfig();
                sender.sendMessage("§a[알림] 고정 부활이 켜졌습니다. 이제 설정된 좌표로 부활합니다.");
            } else if (args[0].equals("끄기")) {
                plugin.getConfig().set("spawn.enabled", false);
                plugin.saveConfig();
                sender.sendMessage("§c[알림] 고정 부활이 꺼졌습니다. 이제 바닐라 방식(침대/리스폰 앵커/월드스폰)으로 부활합니다.");
            } else {
                sender.sendMessage("§c사용법: /고정부활설정 [켜기|끄기]");
            }
            return true;
        }

        // 3. 귀환권 지급 및 좌표 지정 명령어
        if (label.equalsIgnoreCase("귀환권지급")) {
            if (sender instanceof Player) {
                Player player = (Player) sender;

                if (args.length == 0) {
                    player.sendMessage("§c사용법: /귀환권지급 [갯수]  또는  /귀환권지급 좌표지정");
                    return true;
                }

                if (args[0].equals("좌표지정")) {
                    Location loc = player.getLocation();
                    plugin.getConfig().set("return_spawn.world", loc.getWorld().getName());
                    plugin.getConfig().set("return_spawn.x", loc.getX());
                    plugin.getConfig().set("return_spawn.y", loc.getY());
                    plugin.getConfig().set("return_spawn.z", loc.getZ());
                    plugin.getConfig().set("return_spawn.yaw", loc.getYaw());
                    plugin.getConfig().set("return_spawn.pitch", loc.getPitch());
                    plugin.saveConfig();

                    player.sendMessage("§b[🌀] §f현재 위치가 귀환권 도착 좌표로 설정되었습니다!");
                    return true;
                }

                try {
                    int amount = Integer.parseInt(args[0]);
                    ItemStack returnTicket = createReturnTicket();
                    returnTicket.setAmount(amount);
                    ItemGiver.give(player, returnTicket);
                    player.sendMessage("§b[🌀] §f귀환권을 " + amount + "개 지급받았습니다.");
                } catch (NumberFormatException e) {
                    player.sendMessage("§c올바른 숫자를 입력하거나 '좌표지정'을 입력해주세요.");
                }
                return true;
            }
        }

        // 🌟 4. 탐지기 지급 명령어 (추가된 부분) 🌟
        if (label.equalsIgnoreCase("탐지기지급")) {
            if (sender instanceof Player) {
                Player player = (Player) sender;

                if (args.length < 1) {
                    player.sendMessage("§c사용법: /탐지기지급 [다이아몬드|금|철|석탄|구리|레드스톤|청금석|고대잔해] [갯수]");
                    return true;
                }

                String oreType = args[0];
                int amount = 1;

                if (args.length >= 2) {
                    try {
                        amount = Integer.parseInt(args[1]);
                    } catch (NumberFormatException e) {
                        player.sendMessage("§c올바른 갯수(숫자)를 입력해주세요.");
                        return true;
                    }
                }

                ItemStack scannerItem = createOreScanner(oreType);
                if (scannerItem == null) {
                    player.sendMessage("§c존재하지 않는 탐지기입니다. (다이아몬드, 금, 철, 석탄, 구리, 레드스톤, 청금석, 고대잔해 중 선택)");
                    return true;
                }

                scannerItem.setAmount(amount);
                ItemGiver.give(player, scannerItem);
                player.sendMessage("§a[알림] " + oreType + " 탐지기를 " + amount + "개 지급받았습니다.");
                return true;
            }
        }

        return false;
    }

    // --- 아이템 생성기 ---
    private ItemStack createProtectTicket() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§e[✨] 인벤토리 보호권");
        meta.setLore(Arrays.asList(
                "§7소지품에 가지고 있으면 사망 시 1장 소모되어",
                "§7인벤토리와 경험치를 완벽하게 보호해 줍니다."
        ));
        NamespacedKey protectKey = new NamespacedKey(plugin, "protect_ticket");
        meta.getPersistentDataContainer().set(protectKey, org.bukkit.persistence.PersistentDataType.STRING, "true");
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createReturnTicket() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§b[🌀] 귀환권");
        meta.setLore(Arrays.asList(
                "§7우클릭 시 지정된 귀환 장소로 이동합니다.",
                "§7사용 시 1장이 소모됩니다."
        ));
        NamespacedKey returnKey = new NamespacedKey(plugin, "return_ticket");
        meta.getPersistentDataContainer().set(returnKey, org.bukkit.persistence.PersistentDataType.STRING, "true");
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createOreScanner(String oreType) {
        String[] validTypes = {"다이아몬드", "금", "철", "석탄", "구리", "레드스톤", "청금석", "고대잔해"};
        if (!Arrays.asList(validTypes).contains(oreType)) return null;

        ItemStack item = new ItemStack(Material.BLAZE_ROD); // 블레이즈 막대기
        ItemMeta meta = item.getItemMeta();

        // 색깔 없이 순수 텍스트로 지정
        meta.setDisplayName(oreType + " 탐지기");
        meta.setLore(Arrays.asList(
                "우클릭 시 주변 12칸 이내의",
                "가장 가까운 " + oreType + " 광물을 탐지합니다."
        ));

        item.setItemMeta(meta);
        return item;
    }
}