package org.Economy.economyShop.command;

import org.Economy.economyShop.EconomyShopPlugin;
import org.Economy.economyShop.shop.Base64Util;
import org.Economy.economyShop.shop.ShopItemData;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class ShopCommand implements CommandExecutor, TabCompleter {

    private final EconomyShopPlugin plugin;

    public ShopCommand(EconomyShopPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        boolean isAdmin = sender.isOp() || sender.hasPermission("economyshop.admin");

        if (args.length == 1) {
            completions.add("열기"); // 유저, 관리자 공통
            if (isAdmin) {
                completions.add("관리");
                completions.add("목록");
                completions.add("생성");
                completions.add("복사");
                completions.add("삭제");
                completions.add("상품등록");
                completions.add("재등록");
                completions.add("구매설정");
                completions.add("판매설정");
                completions.add("연동설정");
                completions.add("연동해제");
                completions.add("재고풀설정");
                completions.add("재고풀연결");
                completions.add("재고풀해제");
                completions.add("상점설정");
                completions.add("제목변경");
                completions.add("크기변경");
                completions.add("틀변경");
                completions.add("재질변경");
                completions.add("리로드");
                completions.add("리스트추출");
                completions.add("리스트병합");
            }
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("열기")) {
                // '열기' 의 경우 관리자면 다 보이고, 유저면 자신에게 권한(economyshop.open.이름)이 있는 상점만 보임
                for (String shopId : plugin.getShopManager().getShopIds()) {
                    if (isAdmin || sender.hasPermission("economyshop.open." + shopId)) {
                        completions.add(shopId);
                    }
                }
            } else if (isAdmin) {
                // 관리자 전용 명령어의 상점 목록 자동완성
                if (!args[0].equalsIgnoreCase("생성") && !args[0].equalsIgnoreCase("리스트추출") && !args[0].equalsIgnoreCase("리스트병합")) {
                    completions.addAll(plugin.getShopManager().getShopIds());
                }
            }
        } else if (args.length == 3 && isAdmin) {
            if (args[0].equalsIgnoreCase("생성")) {
                completions.add("중간");
                completions.add("크게");
            } else if (args[0].equalsIgnoreCase("틀변경")) {
                completions.add("none"); completions.add("upline"); completions.add("downline");
                completions.add("line"); completions.add("border");
            }
            else if (args[0].equalsIgnoreCase("크기변경")) {
                for (int rows = 1; rows <= 6; rows++) completions.add(String.valueOf(rows));
            }
        } else if (args.length == 4 && isAdmin) {
            if (args[0].equalsIgnoreCase("생성")) {
                completions.add("none"); completions.add("upline"); completions.add("downline");
                completions.add("line"); completions.add("border");
            }
        } else if (args.length == 5 && isAdmin) {
            if (args[0].equalsIgnoreCase("구매설정") || args[0].equalsIgnoreCase("판매설정")) {
                completions.add("무한");
            }
        }

        return completions.stream()
                .filter(s -> s.startsWith(args[args.length - 1]))
                .collect(Collectors.toList());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Player player = (sender instanceof Player) ? (Player) sender : null;
        boolean isAdmin = sender.isOp() || sender.hasPermission("economyshop.admin");

        // ==========================================
        // 🔒 일반 유저 권한 체크 (여기서 컷오프)
        // ==========================================
        if (!isAdmin) {
            // 인자가 없거나 '/상점 열기' 형식이 아닐 경우 전부 차단
            if (args.length < 2 || !args[0].equalsIgnoreCase("열기")) {
                sender.sendMessage("§c[!] 상점 시스템을 이용할 권한이 없습니다.");
                return true;
            }

            String shopName = args[1];
            // 유저에게 'economyshop.open.상점이름' 권한이 있는지 체크
            if (!sender.hasPermission("economyshop.open." + shopName)) {
                sender.sendMessage("§c[!] '" + shopName + "' 상점을 열 수 있는 권한이 없습니다.");
                return true;
            }

            // 권한이 정상적으로 확인되었을 때만 열어줌
            if (player == null) return onlyPlayer(sender);
            if (!plugin.getShopManager().openShop(player, shopName)) {
                player.sendMessage("§c존재하지 않는 상점입니다.");
            }
            return true; // 여기서 일반 유저 로직 종료
        }

        // ==========================================
        // 🔓 관리자(Admin) 전용 로직
        // ==========================================

        if (args.length == 0 || args[0].equalsIgnoreCase("도움말")) {
            sendHelpMessage(sender);
            return true;
        }

        if (args[0].equalsIgnoreCase("리스트추출")) {
            plugin.getShopManager().exportShopList(sender);
            return true;
        }

        if (args[0].equalsIgnoreCase("리스트병합")) {
            plugin.getShopManager().mergeShopList(sender);
            return true;
        }

        if (args[0].equalsIgnoreCase("열기")) {
            if (player == null) return onlyPlayer(sender);
            if (args.length < 2) {
                player.sendMessage("§c사용법: /상점 열기 [상점이름]");
                return true;
            }
            if (!plugin.getShopManager().openShop(player, args[1])) {
                player.sendMessage("§c존재하지 않는 상점입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("관리")) {
            if (player == null) return onlyPlayer(sender);
            if (!plugin.openShopList(player)) {
                player.sendMessage("§cRpgCore가 없어서 관리 창을 열 수 없습니다. /상점 도움말 의 명령어를 사용해주세요.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("목록")) {
            java.util.Set<String> shops = plugin.getShopManager().getShopIds();

            if (shops.isEmpty()) {
                sender.sendMessage("§c현재 등록된 상점이 없습니다.");
            } else {
                sender.sendMessage("");
                sender.sendMessage("§a§l[ 📜 등록된 상점 목록 ]");
                sender.sendMessage("§f" + String.join(", ", shops));
                sender.sendMessage("");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("리로드")) {
            plugin.getShopManager().reloadFromDisk();
            sender.sendMessage("§a[상점] shop.yml 설정을 다시 불러왔습니다.");
            return true;
        }

        if (args[0].equalsIgnoreCase("생성")) {
            if (args.length < 5) {
                sender.sendMessage("§c사용법: /상점 생성 [상점이름] [중간/크게] [틀종류] [GUI제목...]");
                return true;
            }

            String shopId = args[1];
            int size = args[2].equalsIgnoreCase("중간") ? 27 : 54;
            String frameType = args[3];

            StringBuilder titleBuilder = new StringBuilder();
            for (int i = 4; i < args.length; i++) {
                titleBuilder.append(args[i]).append(" ");
            }
            String title = titleBuilder.toString().trim().replace("&", "§");

            if (plugin.getShopManager().createShop(shopId, size, frameType, title)) {
                sender.sendMessage("§a성공적으로 새로운 상점(" + shopId + ")을 생성했습니다!");
            } else {
                sender.sendMessage("§c이미 존재하는 상점 이름입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("복사")) {
            if (args.length < 4) {
                sender.sendMessage("§c사용법: /상점 복사 [원본상점이름] [새상점이름] [새GUI제목...]");
                sender.sendMessage("§7예: /상점 복사 기본상점 기본상점2 &6[제2상점]");
                sender.sendMessage("§7(품목/가격/재고/재고풀/연동 설정이 모두 그대로 복사됩니다. 새 GUI제목은 원본과 반드시 다르게 지정해주세요.)");
                return true;
            }

            String sourceId = args[1];
            String newId = args[2];

            StringBuilder newTitleBuilder = new StringBuilder();
            for (int i = 3; i < args.length; i++) {
                newTitleBuilder.append(args[i]).append(" ");
            }
            String newTitle = newTitleBuilder.toString().trim().replace("&", "§");

            if (plugin.getShopManager().copyShop(sourceId, newId, newTitle)) {
                sender.sendMessage("§a상점(" + sourceId + ")을 상점(" + newId + ")(으)로 복사했습니다! (품목/가격/재고/재고풀/연동 설정 포함)");
            } else {
                sender.sendMessage("§c원본 상점이 존재하지 않거나, 이미 같은 이름(" + newId + ")의 상점이 존재합니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("삭제")) {
            if (args.length < 2) {
                sender.sendMessage("§c사용법: /상점 삭제 [상점이름]");
                return true;
            }

            if (plugin.getShopManager().deleteShop(args[1])) {
                sender.sendMessage("§a상점(" + args[1] + ")이 영구적으로 삭제되었습니다.");
            } else {
                sender.sendMessage("§c존재하지 않는 상점입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("상품등록")) {
            if (player == null) return onlyPlayer(sender);
            if (args.length < 4) {
                player.sendMessage("§c사용법: /상점 상품등록 [상점이름] [등록이름] [슬롯]");
                return true;
            }

            String shopName = args[1], itemName = args[2];
            int slot;

            try {
                slot = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                player.sendMessage("§c슬롯은 숫자로만 입력해주세요.");
                return true;
            }

            ItemStack handItem = player.getInventory().getItemInMainHand();
            if (handItem == null || handItem.getType() == Material.AIR) {
                player.sendMessage("§c상점에 추가할 아이템을 손에 들어주세요.");
                return true;
            }
            ItemStack registerItem = handItem.clone();
            registerItem.setAmount(1);

            String base64Data = Base64Util.itemStackToBase64(registerItem);

            if (plugin.getShopManager().registerItem(shopName, itemName, slot, base64Data)) {
                player.sendMessage("§a성공적으로 " + slot + "번 슬롯에 상품(" + itemName + ")이 진열되었습니다!");
                player.sendMessage("§e이제 /상점 구매설정 또는 /상점 판매설정을 진행해주세요.");
                player.sendMessage("§7(또는 /상점 상점설정 [상점이름] 으로 GUI에서 설정할 수도 있습니다.)");
            } else {
                player.sendMessage("§c상점이 없거나, 슬롯 번호가 잘못되었거나, 이름이 중복되었습니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("재등록")) {
            if (player == null) return onlyPlayer(sender);
            if (args.length < 4) {
                player.sendMessage("§c사용법: /상점 재등록 [상점이름] [등록이름] [슬롯]");
                return true;
            }

            String shopName = args[1], itemName = args[2];
            int slot;

            try {
                slot = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                player.sendMessage("§c슬롯은 숫자로만 입력해주세요.");
                return true;
            }

            ItemStack handItem = player.getInventory().getItemInMainHand();
            if (handItem == null || handItem.getType() == Material.AIR) {
                player.sendMessage("§c교체할 아이템을 손에 들어주세요.");
                return true;
            }
            ItemStack newItem = handItem.clone();
            newItem.setAmount(1);

            String newBase64 = Base64Util.itemStackToBase64(newItem);

            if (plugin.getShopManager().reRegisterItem(shopName, itemName, slot, newBase64)) {
                player.sendMessage("§a상품(" + itemName + ")의 아이템이 손에 든 아이템으로 교체되었습니다!");
                player.sendMessage("§7(가격/재고/판매한도 등 기존 설정은 그대로 유지됩니다)");
            } else {
                player.sendMessage("§c해당 상점이 없거나, " + slot + "번 슬롯에 상품(" + itemName + ")이 등록되어 있지 않습니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("구매설정")) {
            if (args.length < 5) {
                sender.sendMessage("§c사용법: /상점 구매설정 [상점이름] [등록이름] [구매가] [구매제한]");
                sender.sendMessage("§7구매제한에는 숫자 대신 '무한'을 입력할 수도 있습니다.");
                return true;
            }

            String shopName = args[1], itemName = args[2];
            long buyPrice, stock;

            try {
                buyPrice = Long.parseLong(args[3]);
                stock = parseQuantity(args[4]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§c가격과 제한은 숫자로만 입력해주세요. (제한은 '무한'도 가능)");
                return true;
            }

            String refusal = plugin.getShopManager().getRefusal(shopName, itemName);
            if (buyPrice > 0 && refusal != null) {
                sender.sendMessage("§c" + refusal);
                return true;
            }

            if (plugin.getShopManager().setBuyConfig(shopName, itemName, buyPrice, stock)) {
                sender.sendMessage("§a상품(" + itemName + ")의 구매 설정이 완료되었습니다!");
            } else {
                sender.sendMessage("§c상점을 찾을 수 없거나 등록되지 않은 상품 이름입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("판매설정")) {
            if (args.length < 5) {
                sender.sendMessage("§c사용법: /상점 판매설정 [상점이름] [등록이름] [판매가] [매입한도]");
                sender.sendMessage("§7매입한도에는 숫자 대신 '무한'을 입력할 수도 있습니다.");
                return true;
            }

            String shopName = args[1], itemName = args[2];
            long sellPrice, salesLimit;

            try {
                sellPrice = Long.parseLong(args[3]);
                salesLimit = parseQuantity(args[4]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§c가격과 한도는 숫자로만 입력해주세요. (한도는 '무한'도 가능)");
                return true;
            }

            if (plugin.getShopManager().setSellConfig(shopName, itemName, sellPrice, salesLimit)) {
                sender.sendMessage("§a상품(" + itemName + ")의 판매 설정이 완료되었습니다!");
            } else {
                sender.sendMessage("§c상점을 찾을 수 없거나 등록되지 않은 상품 이름입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("연동설정")) {
            if (args.length < 5) {
                sender.sendMessage("§c사용법: /상점 연동설정 [상점이름] [등록이름] [연동될상품이름] [연동수량]");
                sender.sendMessage("§7예: /상점 연동설정 메인상점 다이아몬드검 다이아몬드 2");
                sender.sendMessage("§7(다이아몬드검 1개가 팔릴 때마다, 다이아몬드 재고/매입한도도 2개씩 함께 소모됩니다)");
                return true;
            }

            String shopName = args[1], itemName = args[2], linkedItemName = args[3];
            long linkedAmount;

            try {
                linkedAmount = Long.parseLong(args[4]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§c연동수량은 숫자로 입력해주세요.");
                return true;
            }

            if (linkedAmount <= 0) {
                sender.sendMessage("§c연동수량은 1 이상이어야 합니다.");
                return true;
            }

            if (plugin.getShopManager().setLinkConfig(shopName, itemName, linkedItemName, linkedAmount)) {
                sender.sendMessage("§a상품(" + itemName + ")이 상품(" + linkedItemName + ")과 연동되었습니다! (1개당 " + linkedAmount + "개 연동 소모)");
            } else {
                sender.sendMessage("§c상점/상품을 찾을 수 없거나, 연동 대상 상품이 같은 상점에 존재하지 않거나, 자기 자신을 연동 대상으로 지정했습니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("연동해제")) {
            if (args.length < 3) {
                sender.sendMessage("§c사용법: /상점 연동해제 [상점이름] [등록이름]");
                return true;
            }

            String shopName = args[1], itemName = args[2];

            if (plugin.getShopManager().setLinkConfig(shopName, itemName, null, 0)) {
                sender.sendMessage("§a상품(" + itemName + ")의 연동이 해제되었습니다.");
            } else {
                sender.sendMessage("§c상점을 찾을 수 없거나 등록되지 않은 상품 이름입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("재고풀설정")) {
            if (args.length < 4) {
                sender.sendMessage("§c사용법: /상점 재고풀설정 [상점이름] [풀이름] [수량]");
                sender.sendMessage("§7예: /상점 재고풀설정 메인상점 다이아몬드원석 215");
                return true;
            }

            String shopName = args[1], poolId = args[2];
            long amount;

            try {
                amount = Long.parseLong(args[3]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§c수량은 숫자로 입력해주세요.");
                return true;
            }

            if (amount < 0) {
                sender.sendMessage("§c0 이상의 값을 입력해주세요.");
                return true;
            }

            if (plugin.getShopManager().setPoolAmount(shopName, poolId, amount)) {
                sender.sendMessage("§a재고 풀(" + poolId + ")이 §e" + amount + "§a(으)로 설정되었습니다! (연결된 상품들의 매입한도에 즉시 반영됩니다)");
            } else {
                sender.sendMessage("§c존재하지 않는 상점입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("재고풀연결")) {
            if (args.length < 5) {
                sender.sendMessage("§c사용법: /상점 재고풀연결 [상점이름] [상품이름] [풀이름] [소모단위]");
                sender.sendMessage("§7예: /상점 재고풀연결 메인상점 다이아몬드 다이아몬드원석 1");
                sender.sendMessage("§7예: /상점 재고풀연결 메인상점 다이아몬드블럭 다이아몬드원석 9");
                sender.sendMessage("§7(이 상품의 매입한도가 지정한 풀의 잔량 ÷ 소모단위 값으로 표시/계산됩니다. 구매재고는 이 풀과 무관하게 독립적으로 관리됩니다)");
                return true;
            }

            String shopName = args[1], itemName = args[2], poolId = args[3];
            long unitsPerItem;

            try {
                unitsPerItem = Long.parseLong(args[4]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§c소모단위는 숫자로 입력해주세요.");
                return true;
            }

            if (unitsPerItem <= 0) {
                sender.sendMessage("§c소모단위는 1 이상이어야 합니다.");
                return true;
            }

            if (plugin.getShopManager().setPoolConfig(shopName, itemName, poolId, unitsPerItem)) {
                sender.sendMessage("§a상품(" + itemName + ")이 매입한도 풀(" + poolId + ")에 연결되었습니다! (1개당 " + unitsPerItem + "단위 소모, 구매재고는 독립 관리)");
            } else {
                sender.sendMessage("§c상점을 찾을 수 없거나 등록되지 않은 상품 이름입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("재고풀해제")) {
            if (args.length < 3) {
                sender.sendMessage("§c사용법: /상점 재고풀해제 [상점이름] [상품이름]");
                return true;
            }

            String shopName = args[1], itemName = args[2];

            if (plugin.getShopManager().setPoolConfig(shopName, itemName, null, 1)) {
                sender.sendMessage("§a상품(" + itemName + ")의 재고 풀 연결이 해제되었습니다.");
                sender.sendMessage("§7(재고가 독립 관리로 돌아갑니다. 필요하면 /상점 구매설정 으로 다시 지정해주세요.)");
            } else {
                sender.sendMessage("§c상점을 찾을 수 없거나 등록되지 않은 상품 이름입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("상점설정")) {
            if (player == null) return onlyPlayer(sender);
            if (args.length < 2) {
                player.sendMessage("§c사용법: /상점 상점설정 [상점이름]");
                return true;
            }

            if (!plugin.getShopSettingsManager().openMainSettingsUI(player, args[1])) {
                player.sendMessage("§c존재하지 않는 상점입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("제목변경")) {
            if (args.length < 3) {
                sender.sendMessage("§c사용법: /상점 제목변경 [상점이름] [새GUI제목...]");
                return true;
            }
            String title = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
            return changeLook(sender, args[1], look -> look.set("title", title), "§a상점(" + args[1] + ")의 제목을 바꿨습니다.");
        }

        if (args[0].equalsIgnoreCase("크기변경")) {
            if (args.length < 3 || !args[2].matches("[1-6]")) {
                sender.sendMessage("§c사용법: /상점 크기변경 [상점이름] [줄 수 1~6]");
                return true;
            }
            int rows = Integer.parseInt(args[2]);
            return changeLook(sender, args[1], look -> look.set("size", rows * 9), "§a상점(" + args[1] + ")의 크기를 " + rows + "줄로 바꿨습니다.");
        }

        if (args[0].equalsIgnoreCase("틀변경")) {
            if (args.length < 3) {
                sender.sendMessage("§c사용법: /상점 틀변경 [상점이름] [none/line/border]");
                return true;
            }

            if (plugin.getShopManager().changeShopFrame(args[1], args[2])) {
                sender.sendMessage("§a상점(" + args[1] + ")의 틀이 [" + args[2] + "](으)로 성공적으로 변경되었습니다!");
            } else {
                sender.sendMessage("§c존재하지 않는 상점입니다.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("재질변경")) {
            if (player == null) return onlyPlayer(sender);
            if (args.length < 2) {
                player.sendMessage("§c사용법: /상점 재질변경 [상점이름]");
                return true;
            }

            ItemStack handItem = player.getInventory().getItemInMainHand();
            if (handItem == null || handItem.getType() == Material.AIR) {
                player.sendMessage("§c틀 재질로 덮어씌울 블록(유리 등)을 손에 들어주세요.");
                return true;
            }

            if (plugin.getShopManager().changeFrameMaterial(args[1], handItem.getType())) {
                player.sendMessage("§a상점(" + args[1] + ")의 재질이 손에 든 블록으로 변경되었습니다!");
            } else {
                player.sendMessage("§c존재하지 않는 상점입니다.");
            }
            return true;
        }

        sender.sendMessage("§c알 수 없는 명령어거나 잘못 입력했습니다. 아래 도움말을 확인해주세요.");
        sendHelpMessage(sender);
        return true;
    }

    private boolean changeLook(CommandSender sender, String shopId, Consumer<ConfigurationSection> edit, String done) {
        try {
            plugin.getShopManager().changeLook(shopId, edit);
            sender.sendMessage(done);
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + e.getMessage());
        }
        return true;
    }

    private long parseQuantity(String input) {
        if (input.equalsIgnoreCase("무한") || input.equalsIgnoreCase("infinite")) {
            return ShopItemData.INFINITE;
        }
        return Long.parseLong(input);
    }

    private boolean onlyPlayer(CommandSender sender) {
        sender.sendMessage("§c이 명령어는 플레이어만 사용할 수 있습니다.");
        return true;
    }

    private void sendHelpMessage(CommandSender sender) {
        sender.sendMessage("§6§l[ 💰 Economy Shop 시스템 ]");
        sender.sendMessage("§e/상점 열기 [상점이름]");
        sender.sendMessage("§e/상점 관리 §7(상점을 만들고 고치는 창)");
        sender.sendMessage("§f/상점 목록 §7(등록된 상점 ID 확인)");
        sender.sendMessage("§f/상점 복사 [원본상점이름] [새상점이름] [새GUI제목...] §7(품목/가격/재고 전부 복사)");
        sender.sendMessage("§f/상점 상품등록 [상점이름] [상품명] [슬롯]");
        sender.sendMessage("§f/상점 재등록 [상점이름] [상품명] [슬롯]");
        sender.sendMessage("§f/상점 구매설정 [상점이름] [상품명] [구매가] [구매제한/무한]");
        sender.sendMessage("§f/상점 판매설정 [상점이름] [상품명] [판매가] [매입한도/무한]");
        sender.sendMessage("§f/상점 연동설정 [상점이름] [상품명] [연동될상품명] [연동수량] §7(A 소모 시 B도 함께 소모)");
        sender.sendMessage("§f/상점 연동해제 [상점이름] [상품명]");
        sender.sendMessage("§f/상점 재고풀설정 [상점이름] [풀이름] [수량] §7(매입 가능 총량 설정)");
        sender.sendMessage("§f/상점 재고풀연결 [상점이름] [상품명] [풀이름] [소모단위] §7(예: 블럭=9, 낱개=1) - 매입한도가 이 풀로 공유됨");
        sender.sendMessage("§f/상점 재고풀해제 [상점이름] [상품명]");
        sender.sendMessage("§f/상점 상점설정 [상점이름]");
        sender.sendMessage("§f/상점 제목변경 [상점이름] [새GUI제목...]");
        sender.sendMessage("§f/상점 크기변경 [상점이름] [줄 수 1~6]");
        sender.sendMessage("§f/상점 틀변경 [상점이름] [none/upline/downline/line/border]");
        sender.sendMessage("§f/상점 재질변경 [상점이름] §7(손에 블록 들고 사용)");
        sender.sendMessage("§e/상점 리스트추출 §7(가격을 관리하기 쉬운 파일로 내보냄)");
        sender.sendMessage("§e/상점 리스트병합 §7(수정된 가격/재고 파일을 서버에 적용 및 백업)");
        sender.sendMessage("§f/상점 리로드");
    }
}