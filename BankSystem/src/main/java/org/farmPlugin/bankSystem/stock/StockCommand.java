package org.farmPlugin.bankSystem.stock;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class StockCommand implements CommandExecutor, TabCompleter {
    private final StockManager stockManager;
    public StockCommand(StockManager stockManager) { this.stockManager = stockManager; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("콘솔에서는 사용할 수 없습니다.");
            return true;
        }

        boolean isAdmin = player.isOp() || player.hasPermission("banksystem.admin");

        if (args.length == 0 || args[0].equals("도움말")) {
            if (isAdmin) {
                player.sendMessage("§e====== [ 어드민 주식 관리 ] ======");
                player.sendMessage("§f/주식 목록, /주식 구매목록, /주식 열기, /주식 바로등락");
                player.sendMessage("§f/주식 장시작 §7- 주식 거래소 장 열기 및 시세 변동 시작");
                player.sendMessage("§f/주식 장종료 §7- 주식 거래소 장 닫기 및 시세 변동 중지");
                player.sendMessage("§f/주식 주식설정 §7- 주식 관리 GUI (등록 / 수정 / 삭제)");
            } else {
                player.sendMessage("§e/주식 열기 §f- 주식 거래소를 엽니다.");
            }
            return true;
        }

        if (!isAdmin && !args[0].equals("열기")) {
            player.sendMessage("§c권한이 없습니다."); return true;
        }

        switch (args[0]) {
            case "열기":
                if (!stockManager.isMarketOpen()) {
                    if (!isAdmin) { player.sendMessage("§c운영자에게 문의하여 주식을 열어주세요."); return true; } 
                    else player.sendMessage("§e[경고] §c장이 마감되었지만 관리자 권한으로 엽니다.");
                }
                stockManager.openStockGUI(player);
                break;
            case "장시작":
                if (stockManager.isMarketOpen()) return true;
                stockManager.setMarketOpen(true);
                Bukkit.broadcastMessage("§b[증권 거래소] §f주식 장이 시작되었습니다!");
                break;
            case "장종료":
                if (!stockManager.isMarketOpen()) return true;
                stockManager.setMarketOpen(false);
                Bukkit.broadcastMessage("§b[증권 거래소] §c장이 마감되어 시세 변동이 중지됩니다.");
                for (Player p : Bukkit.getOnlinePlayers()) {
                    String t = p.getOpenInventory().getTitle();
                    if (t.equals("§0증권 거래소") || t.startsWith("§0레버리지: ")) { p.closeInventory(); p.sendMessage("§c장이 마감되었습니다."); }
                }
                break;
            case "바로등락":
                stockManager.fluctuateAll();
                player.sendMessage("§a[주식] 타이머를 스킵하고 즉시 변동시켰습니다!");
                break;
            case "주식설정":
                stockManager.openAdminGUI(player);
                break;
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> comps = new ArrayList<>();
        boolean isAdmin = sender.isOp() || sender.hasPermission("banksystem.admin");
        if (args.length == 1) {
            if (isAdmin) {
                for (String s : Arrays.asList("도움말", "목록", "구매목록", "열기", "주식설정", "바로등락", "장시작", "장종료")) if (s.startsWith(args[0])) comps.add(s);
            } else if ("열기".startsWith(args[0])) comps.add("열기");
        }
        return comps;
    }
}