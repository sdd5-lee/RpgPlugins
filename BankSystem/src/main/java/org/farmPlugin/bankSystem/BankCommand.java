package org.farmPlugin.bankSystem;

import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class BankCommand implements CommandExecutor, TabCompleter {
    BankManager bankManager;
    AttackGuiManager attackGuiManager;

    public BankCommand(BankManager bankManager, AttackGuiManager attackGuiManager){
        this.bankManager = bankManager;
        this.attackGuiManager = attackGuiManager;
    }

    private String formatMoneyShort(long amount) {
        if (amount >= 1_000_000_000_000L) {
            return String.format("%.1f조", amount / 1_000_000_000_000.0).replace(".0조", "조");
        } else if (amount >= 100_000_000L) {
            return String.format("%.1f억", amount / 100_000_000.0).replace(".0억", "억");
        } else if (amount >= 10_000L) {
            return String.format("%.1f만", amount / 10_000.0).replace(".0만", "만");
        }
        return String.format("%,d", amount);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("돈")) return false;

        Player player = (sender instanceof Player) ? (Player) sender : null;

        if (args.length == 0) {
            if (player != null) {
                sender.sendMessage("§a내 잔액: §f" + formatMoneyShort(bankManager.getMoney(player.getUniqueId())) + "원");
            } else {
                sender.sendMessage("§c콘솔에서는 닉네임을 입력해 잔고를 확인하세요. 예: /돈 [닉네임]");
            }
            return true;
        }

        String subCommand = args[0].toLowerCase();

        switch (subCommand) {
            case "도움말":
                sendHelpMessage(sender);
                break;

            case "수표":
                if (player == null) return onlyPlayer(sender);
                if (args.length < 2) {
                    sender.sendMessage("§c사용법: /돈 수표 [금액]");
                    return true;
                }
                try {
                    withdrawMoney(player, Long.parseLong(args[1]));
                } catch (NumberFormatException e){
                    sender.sendMessage("§c숫자만 입력하세요.");
                }
                break;

            case "랭킹":
                if (!sender.isOp()) return noPermission(sender);
                checkRank(sender);
                break;

            case "주기":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 3) {
                    sender.sendMessage("§c사용법: /돈 주기 [닉네임] [금액]");
                    return true;
                }
                handleMoneyModification(sender, args[1], args[2], true);
                break;

            case "설정":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 3) {
                    sender.sendMessage("§c사용법: /돈 설정 [닉네임] [금액]");
                    return true;
                }
                handleMoneyModification(sender, args[1], args[2], false);
                break;
            case "지불":
                if (player == null) return onlyPlayer(sender);
                if (args.length < 2) {
                    sender.sendMessage("§c사용법: /돈 지불 [금액]");
                    return true;
                }
                try {
                    long amount = Long.parseLong(args[1]);
                    if (amount <= 0) {
                        sender.sendMessage("§c금액은 1원 이상이어야 합니다.");
                        return true;
                    }
                    if (bankManager.getMoney(player.getUniqueId()) < amount){
                        player.sendMessage("§c잔액이 부족합니다");
                        return true;
                    }
                    bankManager.withdraw(player.getUniqueId(), amount);
                    sender.sendMessage("§a" + formatMoneyShort(amount) + "원§a을 지불하였습니다.");
                }catch (NumberFormatException e){
                    sender.sendMessage("§c금액 부분에는 숫자만 입력해 주세요.");
                }
                break;
            case "공격권":
                if (!sender.isOp()) return noPermission(sender);
                if (player == null) return onlyPlayer(sender);
                if (args.length < 3) {
                    sender.sendMessage("§c사용법: /돈 공격권 [닉네임] [금액]");
                    return true;
                }
                try {
                    String targetName = args[1];
                    OfflinePlayer attackTarget = Bukkit.getOfflinePlayer(targetName);

                    if (!attackTarget.hasPlayedBefore() && !attackTarget.isOnline()) {
                        sender.sendMessage("§c해당 유저(" + targetName + ")를 찾을 수 없습니다.");
                        return true;
                    }
                    if (AttackSettings.isExcludeOps() && attackTarget.isOp()) {
                        sender.sendMessage("§c현재 운영자는 공격 대상에서 제외되어 있습니다. (/돈 운영자제외 off 로 해제 가능)");
                        return true;
                    }
                    if (AttackSettings.isExcludedTarget(attackTarget.getUniqueId())) {
                        sender.sendMessage("§c해당 유저(" + attackTarget.getName() + ")는 공격 대상에서 제외되어 있습니다. (/돈 대상제외 제거 로 해제 가능)");
                        return true;
                    }

                    long amount = Long.parseLong(args[2]);
                    if (amount <= 0) {
                        sender.sendMessage("§c금액은 1원 이상이어야 합니다.");
                        return true;
                    }
                    if (amount > AttackSettings.MAX_ATTACK_AMOUNT) {
                        amount = AttackSettings.MAX_ATTACK_AMOUNT;
                        sender.sendMessage("§7(공격권 최대 한도는 " + formatMoneyShort(AttackSettings.MAX_ATTACK_AMOUNT) + "원이라 자동으로 조정되었습니다)");
                    }

                    ItemStack attackTicket = createAttackTicketItem(amount, attackTarget.getUniqueId(), attackTarget.getName());
                    giveTicket(player, attackTicket);
                    sender.sendMessage("§a" + attackTarget.getName() + "§a님을 대상으로 하는 §f"
                            + formatMoneyShort(amount) + "원§a짜리 공격권을 발급했습니다!");

                } catch (NumberFormatException e){
                    sender.sendMessage("§c금액 부분에는 숫자만 입력하세요.");
                }
                break;

            case "랜덤공격권":
                if (!sender.isOp()) return noPermission(sender);
                if (player == null) return onlyPlayer(sender);
                if (args.length < 2) {
                    sender.sendMessage("§c사용법: /돈 랜덤공격권 [금액]");
                    return true;
                }
                try {
                    long amount = Long.parseLong(args[1]);
                    if (amount <= 0) {
                        sender.sendMessage("§c금액은 1원 이상이어야 합니다.");
                        return true;
                    }
                    if (amount > AttackSettings.MAX_ATTACK_AMOUNT) {
                        amount = AttackSettings.MAX_ATTACK_AMOUNT;
                        sender.sendMessage("§7(공격권 최대 한도는 " + formatMoneyShort(AttackSettings.MAX_ATTACK_AMOUNT) + "원이라 자동으로 조정되었습니다)");
                    }

                    double multiplier = AttackSettings.rollMultiplier();
                    long finalAmount = AttackSettings.applyMultiplier(amount, multiplier);

                    ItemStack randomTicket = createRandomAttackTicketItem(finalAmount);
                    giveTicket(player, randomTicket);

                    String multiplierText = String.format("%.2f", multiplier);
                    String sign = multiplier >= 0 ? "§a+" : "§c";
                    sender.sendMessage("§7적용된 배수: " + sign + multiplierText + "§7배 (기준 " + formatMoneyShort(amount) + "원)");
                    sender.sendMessage("§a최종 §d랜덤 공격권§a 위력 §f" + formatMoneyShort(finalAmount) + "원§a을 발급했습니다!");

                } catch (NumberFormatException e){
                    sender.sendMessage("§c숫자만 입력하세요.");
                }
                break;

            case "공격권지급":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 4) {
                    sender.sendMessage("§c사용법: /돈 공격권지급 [받는사람] [공격대상] [금액]");
                    return true;
                }
                try {
                    Player recipient = Bukkit.getPlayerExact(args[1]);
                    if (recipient == null) {
                        sender.sendMessage("§c받는사람(" + args[1] + ")이 온라인 상태가 아닙니다.");
                        return true;
                    }

                    String targetName = args[2];
                    OfflinePlayer attackTarget = Bukkit.getOfflinePlayer(targetName);

                    if (!attackTarget.hasPlayedBefore() && !attackTarget.isOnline()) {
                        sender.sendMessage("§c해당 유저(" + targetName + ")를 찾을 수 없습니다.");
                        return true;
                    }
                    if (AttackSettings.isExcludeOps() && attackTarget.isOp()) {
                        sender.sendMessage("§c현재 운영자는 공격 대상에서 제외되어 있습니다. (/돈 운영자제외 off 로 해제 가능)");
                        return true;
                    }
                    if (AttackSettings.isExcludedTarget(attackTarget.getUniqueId())) {
                        sender.sendMessage("§c해당 유저(" + attackTarget.getName() + ")는 공격 대상에서 제외되어 있습니다. (/돈 대상제외 제거 로 해제 가능)");
                        return true;
                    }

                    long amount = Long.parseLong(args[3]);
                    if (amount <= 0) {
                        sender.sendMessage("§c금액은 1원 이상이어야 합니다.");
                        return true;
                    }
                    if (amount > AttackSettings.MAX_ATTACK_AMOUNT) {
                        amount = AttackSettings.MAX_ATTACK_AMOUNT;
                        sender.sendMessage("§7(공격권 최대 한도는 " + formatMoneyShort(AttackSettings.MAX_ATTACK_AMOUNT) + "원이라 자동으로 조정되었습니다)");
                    }

                    ItemStack attackTicket = createAttackTicketItem(amount, attackTarget.getUniqueId(), attackTarget.getName());
                    giveTicket(recipient, attackTicket);
                    sender.sendMessage("§a" + recipient.getName() + "§a님에게 §e" + attackTarget.getName()
                            + "§a 대상 §f" + formatMoneyShort(amount) + "원§a짜리 공격권을 지급했습니다!");

                } catch (NumberFormatException e){
                    sender.sendMessage("§c금액 부분에는 숫자만 입력하세요.");
                }
                break;

            case "랜덤공격권지급":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 2) {
                    sender.sendMessage("§c사용법: /돈 랜덤공격권지급 [받는사람]");
                    return true;
                }
                Player recipient = Bukkit.getPlayerExact(args[1]);
                if (recipient == null) {
                    sender.sendMessage("§c받는사람(" + args[1] + ")이 온라인 상태가 아닙니다.");
                    return true;
                }

                recipient.sendMessage("§8=================================");
                recipient.sendMessage("§d[랜덤 공격권] §f발급할 §f금액§f을 채팅에 입력하세요!");
                recipient.sendMessage("§7(입력한 금액만큼 잔액에서 차감되며,");
                recipient.sendMessage("§7 -50%~+200% 사이의 무작위 배수가 적용되어 최종 위력이 정해집니다)");
                recipient.sendMessage("§7(취소하시려면 '취소'라고 입력하세요)");
                recipient.sendMessage("§8=================================");

                if (!(sender instanceof Player) || !sender.getName().equals(recipient.getName())) {
                    sender.sendMessage("§a" + recipient.getName() + "님에게 금액 입력을 요청했습니다.");
                }

                // 채팅 리스너에게 이 행동(람다식)을 대기열에 넣어달라고 위임
                attackGuiManager.requestAmountInput(recipient.getUniqueId(), (rawAmount) -> {
                    Bukkit.getScheduler().runTask(BankSystem.getInstance(), () -> {
                        long amount = rawAmount;
                        if (amount > AttackSettings.MAX_ATTACK_AMOUNT) {
                            amount = AttackSettings.MAX_ATTACK_AMOUNT;
                            recipient.sendMessage("§7(지불 금액은 최대 " + formatMoneyShort(AttackSettings.MAX_ATTACK_AMOUNT) + "원까지라 자동으로 조정되었습니다)");
                        }

                        long balance = bankManager.getMoney(recipient.getUniqueId());

                        if (balance < amount) {
                            recipient.sendMessage("§c잔액이 부족합니다.");
                            return;
                        }

                        bankManager.withdraw(recipient.getUniqueId(), amount);

                        double multiplier = AttackSettings.rollMultiplier();
                        long finalAmount = AttackSettings.applyMultiplier(amount, multiplier);

                        ItemStack randomTicket = createRandomAttackTicketItem(finalAmount);
                        giveTicket(recipient, randomTicket);
                        TicketPurchaseLog.record(recipient.getUniqueId(), "랜덤", amount, finalAmount);

                        String multiplierText = String.format("%.2f", multiplier);
                        String sign = multiplier >= 0 ? "§a+" : "§c";
                        recipient.sendMessage("§7지불한 금액: §f" + formatMoneyShort(amount) + "원");
                        recipient.sendMessage("§7적용된 배수: " + sign + multiplierText + "§7배");
                        recipient.sendMessage("§e최종 §d랜덤 공격권§e 위력: §f" + formatMoneyShort(finalAmount) + "원");
                        recipient.sendMessage("§a인벤토리로 §d랜덤 공격권§a이 지급되었습니다!");
                    });
                });
                break;

            case "운영자제외":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 2) {
                    sender.sendMessage("§e현재 상태: " + (AttackSettings.isExcludeOps() ? "§aON §f(운영자는 공격 대상에서 제외됨)" : "§cOFF §f(운영자도 공격 대상에 포함됨)"));
                    sender.sendMessage("§7사용법: /돈 운영자제외 [on/off]");
                    return true;
                }
                String toggle = args[1].toLowerCase();
                if (toggle.equals("on")) {
                    AttackSettings.setExcludeOps(true);
                    sender.sendMessage("§a운영자를 공격 대상(랜덤 공격 풀 및 GUI 선택 목록)에서 제외하도록 설정했습니다.");
                } else if (toggle.equals("off")) {
                    AttackSettings.setExcludeOps(false);
                    sender.sendMessage("§a운영자도 공격 대상에 포함되도록 설정했습니다.");
                } else {
                    sender.sendMessage("§c사용법: /돈 운영자제외 [on/off]");
                }
                break;

            case "대상제외":
                if (!sender.isOp()) return noPermission(sender);
                if (args.length < 2) {
                    sender.sendMessage("§7사용법: /돈 대상제외 [추가/제거/목록] [닉네임]");
                    return true;
                }
                String subAction = args[1].toLowerCase();

                if (subAction.equals("목록")) {
                    Map<UUID, String> excluded = AttackSettings.getExcludedTargets();
                    if (excluded.isEmpty()) {
                        sender.sendMessage("§7현재 공격 대상에서 제외된 유저가 없습니다.");
                        return true;
                    }
                    sender.sendMessage("§8=== 공격 대상제외 목록 (" + excluded.size() + "명) ===");
                    for (String name : excluded.values()) {
                        sender.sendMessage("§7- §f" + name);
                    }
                    return true;
                }

                if (args.length < 3) {
                    sender.sendMessage("§7사용법: /돈 대상제외 [추가/제거] [닉네임]");
                    return true;
                }
                String excludeName = args[2];
                OfflinePlayer excludeTarget = Bukkit.getOfflinePlayer(excludeName);
                if (!excludeTarget.hasPlayedBefore() && !excludeTarget.isOnline()) {
                    sender.sendMessage("§c해당 유저(" + excludeName + ")를 찾을 수 없습니다.");
                    return true;
                }

                if (subAction.equals("추가")) {
                    if (AttackSettings.addExcludedTarget(excludeTarget.getUniqueId(), excludeTarget.getName())) {
                        sender.sendMessage("§a" + excludeTarget.getName() + "§a님을 공격 대상에서 제외했습니다.");
                    } else {
                        sender.sendMessage("§e" + excludeTarget.getName() + "§f님은 이미 대상제외 목록에 있습니다.");
                    }
                } else if (subAction.equals("제거")) {
                    if (AttackSettings.removeExcludedTarget(excludeTarget.getUniqueId())) {
                        sender.sendMessage("§a" + excludeTarget.getName() + "§a님을 대상제외 목록에서 제거했습니다. (다시 공격 대상이 됩니다)");
                    } else {
                        sender.sendMessage("§e" + excludeTarget.getName() + "§f님은 대상제외 목록에 없습니다.");
                    }
                } else {
                    sender.sendMessage("§7사용법: /돈 대상제외 [추가/제거/목록] [닉네임]");
                }
                break;

            case "마지막공격자":
                if (args.length < 2) {
                    if (player == null) {
                        sender.sendMessage("§c사용법: /돈 마지막공격자 [닉네임]");
                        return true;
                    }
                    checkLastAttacker(sender, player.getUniqueId(), player.getName());
                    return true;
                }
                String lookupName = args[1];
                if (!sender.isOp() && (player == null || !player.getName().equalsIgnoreCase(lookupName))) {
                    return noPermission(sender);
                }
                OfflinePlayer lookupTarget = Bukkit.getOfflinePlayer(lookupName);
                if (!lookupTarget.hasPlayedBefore() && !lookupTarget.isOnline()) {
                    sender.sendMessage("§c해당 유저(" + lookupName + ")를 찾을 수 없습니다.");
                    return true;
                }
                checkLastAttacker(sender, lookupTarget.getUniqueId(), lookupTarget.getName());
                break;

            case "구매내역":
                if (args.length < 2) {
                    if (player == null) {
                        sender.sendMessage("§c사용법: /돈 구매내역 [닉네임]");
                        return true;
                    }
                    checkPurchaseHistory(sender, player.getUniqueId(), player.getName());
                    return true;
                }
                String purchaseLookupName = args[1];
                if (!sender.isOp() && (player == null || !player.getName().equalsIgnoreCase(purchaseLookupName))) {
                    return noPermission(sender);
                }
                OfflinePlayer purchaseLookupTarget = Bukkit.getOfflinePlayer(purchaseLookupName);
                if (!purchaseLookupTarget.hasPlayedBefore() && !purchaseLookupTarget.isOnline()) {
                    sender.sendMessage("§c해당 유저(" + purchaseLookupName + ")를 찾을 수 없습니다.");
                    return true;
                }
                checkPurchaseHistory(sender, purchaseLookupTarget.getUniqueId(), purchaseLookupTarget.getName());
                break;

            case "공격권gui":
                Player viewer;
                if (player != null) {
                    viewer = player;
                } else {
                    if (args.length < 2) {
                        sender.sendMessage("§c사용법(콘솔): 돈 공격권gui [플레이어]");
                        return true;
                    }
                    viewer = Bukkit.getPlayerExact(args[1]);
                    if (viewer == null) {
                        sender.sendMessage("§c해당 플레이어가 온라인 상태가 아닙니다.");
                        return true;
                    }
                }
                attackGuiManager.openTargetSelection(viewer);
                break;

            default:
                if (sender.isOp()) {
                    OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
                    if (target.hasPlayedBefore() || target.isOnline()){
                        sender.sendMessage("§a" + args[0] + "님의 잔액: §f" + formatMoneyShort(bankManager.getMoney(target.getUniqueId())) + "원");
                    } else {
                        sender.sendMessage("§c없는 플레이어입니다.");
                    }
                } else {
                    sender.sendMessage("§c잘못된 명령어입니다! 아래 명령어를 확인해 주세요.");
                    sendHelpMessage(sender);
                }
                break;
        }
        return true;
    }

    // 공격권을 지급한다. 인벤토리에 못 들어가면 발밑에 떨어뜨린다.
    // 환불하면 배수를 다시 뽑을 수 있으므로 수표와 달리 취소하지 않는다.
    static void giveTicket(Player player, ItemStack ticket) {
        // 죽은 상태에서 인벤토리에 넣은 아이템은 부활할 때 사라진다.
        if (player.isDead()) {
            player.getWorld().dropItem(player.getLocation(), ticket);
            return;
        }
        for (ItemStack left : player.getInventory().addItem(ticket).values()) {
            player.getWorld().dropItem(player.getLocation(), left);
            player.sendMessage("§c인벤토리가 가득 차서 공격권이 바닥에 떨어졌습니다!");
        }
    }

    private ItemStack createAttackTicketItem(long amount, UUID targetUuid, String targetName) {
        ItemStack ticket = new ItemStack(Material.PAPER);
        ItemMeta meta = ticket.getItemMeta();
        if (meta != null) {
            NamespacedKey attackKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_amount");
            NamespacedKey targetKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_target");

            meta.getPersistentDataContainer().set(attackKey, PersistentDataType.LONG, amount);
            meta.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, targetUuid.toString());

            meta.setDisplayName("§c§l[ 자산 공격권 ]");
            List<String> lore = new ArrayList<>();
            lore.add("§8§m------------------------");
            lore.add("§7우클릭 시 아래 대상의 자산을 즉시 공격합니다.");
            lore.add("§e대상: §f" + (targetName != null ? targetName : "알 수 없음"));
            lore.add("");
            lore.add("§c차감 타격액: §f" + formatMoneyShort(amount) + "원");
            lore.add("§8§m------------------------");
            meta.setLore(lore);

            ticket.setItemMeta(meta);
        }
        return ticket;
    }

    private ItemStack createRandomAttackTicketItem(long amount) {
        ItemStack ticket = new ItemStack(Material.PAPER);
        ItemMeta meta = ticket.getItemMeta();
        if (meta != null) {
            NamespacedKey attackKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_amount");
            NamespacedKey randomKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_random");

            meta.getPersistentDataContainer().set(attackKey, PersistentDataType.LONG, amount);
            meta.getPersistentDataContainer().set(randomKey, PersistentDataType.BYTE, (byte) 1);

            meta.setDisplayName("§5§l[ 랜덤 공격권 ]");
            List<String> lore = new ArrayList<>();
            lore.add("§8§m------------------------");
            lore.add("§7우클릭 시 §f온라인 플레이어 §7중 무작위로");
            lore.add("§7대상(사용자 본인 포함)을 선정하여");
            lore.add("§7자산을 변동시킵니다.");
            lore.add("§7(20% 확률로 지급 / 80% 확률로 차감)");
            lore.add("");
            lore.add("§d변동 금액: §f" + formatMoneyShort(amount) + "원");
            lore.add("§8§m------------------------");
            meta.setLore(lore);

            ticket.setItemMeta(meta);
        }
        return ticket;
    }

    private void handleMoneyModification(CommandSender sender, String playerName, String amountStr, boolean isAdd) {
        OfflinePlayer target = Bukkit.getOfflinePlayer(playerName);
        if (target.hasPlayedBefore() || target.isOnline()){
            try{
                long amount = Long.parseLong(amountStr);

                if (isAdd) {
                    bankManager.addMoney(target.getUniqueId(), amount);
                    sender.sendMessage("§a" + target.getName() + "님에게 §f" + formatMoneyShort(amount) + "원§a을 지급했습니다!");
                }
                else {
                    bankManager.setMoney(target.getUniqueId(), amount);
                    sender.sendMessage("§a" + target.getName() + "님의 돈을 §f" + formatMoneyShort(amount) + "원§a으로 설정했습니다.");
                }
            } catch (NumberFormatException e){
                sender.sendMessage("§c금액 부분에는 숫자만 입력해 주세요.");
            }
        } else {
            sender.sendMessage("§c없는 플레이어입니다.");
        }
    }

    private boolean noPermission(CommandSender sender) {
        sender.sendMessage("§c권한이 없습니다.");
        return true;
    }

    private boolean onlyPlayer(CommandSender sender) {
        sender.sendMessage("§c이 명령어는 인게임 내에서 플레이어만 사용할 수 있습니다.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            List<String> subCommands = new ArrayList<>(Arrays.asList("도움말", "수표", "공격권gui", "마지막공격자", "구매내역"));

            if (sender.isOp()) {
                subCommands.addAll(Arrays.asList("랭킹", "주기", "설정", "공격권", "랜덤공격권", "공격권지급", "랜덤공격권지급", "지불", "운영자제외", "대상제외"));
                for (Player p : Bukkit.getOnlinePlayers()) {
                    subCommands.add(p.getName());
                }
            }

            String currentArg = args[0].toLowerCase();
            for (String sub : subCommands) {
                if (sub.toLowerCase().startsWith(currentArg)) completions.add(sub);
            }
        }
        else if (args.length == 2) {
            String subCommand = args[0].toLowerCase();
            if (subCommand.equals("운영자제외") && sender.isOp()) {
                String currentArg = args[1].toLowerCase();
                for (String opt : List.of("on", "off")) {
                    if (opt.startsWith(currentArg)) completions.add(opt);
                }
            }
            else if (subCommand.equals("대상제외") && sender.isOp()) {
                String currentArg = args[1].toLowerCase();
                for (String opt : List.of("추가", "제거", "목록")) {
                    if (opt.startsWith(currentArg)) completions.add(opt);
                }
            }
            else if (sender.isOp() && (subCommand.equals("주기") || subCommand.equals("설정") || subCommand.equals("공격권")
                    || subCommand.equals("공격권지급") || subCommand.equals("랜덤공격권지급") || subCommand.equals("마지막공격자")
                    || subCommand.equals("구매내역"))) {
                String currentArg = args[1].toLowerCase();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase().startsWith(currentArg)) completions.add(p.getName());
                }
            }
        }
        else if (args.length == 3) {
            String subCommand = args[0].toLowerCase();
            if (sender.isOp() && subCommand.equals("공격권지급")) {
                String currentArg = args[2].toLowerCase();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase().startsWith(currentArg)) completions.add(p.getName());
                }
            }
            else if (sender.isOp() && subCommand.equals("대상제외")
                    && (args[1].equalsIgnoreCase("추가") || args[1].equalsIgnoreCase("제거"))) {
                String currentArg = args[2].toLowerCase();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase().startsWith(currentArg)) completions.add(p.getName());
                }
            }
        }

        return completions;
    }

    public void withdrawMoney(Player player, Long amount){
        UUID uuid = player.getUniqueId();

        if (amount < 10){
            player.sendMessage("§c10원 미만의 수표는 뽑을 수 없습니다.");
            return;
        }
        // 죽은 상태에서 인벤토리에 넣은 아이템은 부활할 때 사라진다.
        if (player.isDead()){
            player.sendMessage("§c지금은 수표를 뽑을 수 없습니다.");
            return;
        }
        if (bankManager.getMoney(uuid) < amount){
            player.sendMessage("§c잔액이 부족합니다");
            return;
        }

        bankManager.addMoney(uuid, -amount);

        ItemStack cheque = amountCheck(amount);
        ItemMeta meta = cheque.getItemMeta();

        if (meta != null) {
            NamespacedKey amountKey = new NamespacedKey(BankSystem.getInstance(), "cheque_amount");
            meta.getPersistentDataContainer().set(amountKey, PersistentDataType.LONG, amount);

            String formattedAmount = formatMoneyShort(amount);

            if (bankManager.getSettings() != null){
                String nameFormat = bankManager.getSettings().getString("cheque-text.name", "&a[수표] &f{amount}&f원");
                nameFormat = nameFormat.replace("{amount}", formattedAmount);
                meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', nameFormat));

                List<String> loreFormat = bankManager.getSettings().getStringList("cheque-text.lore");
                List<String> coloredLore = new ArrayList<>();
                for (String line : loreFormat) {
                    line = line.replace("{player}", player.getName()).replace("{amount}", formattedAmount);
                    coloredLore.add(ChatColor.translateAlternateColorCodes('&', line));
                }
                meta.setLore(coloredLore);
            }
            cheque.setItemMeta(meta);
        }

        if (!player.getInventory().addItem(cheque).isEmpty()) {
            bankManager.addMoney(uuid, amount);
            player.sendMessage("§c인벤토리가 가득 차서 수표를 발행하지 못했습니다. 돈은 빠지지 않았습니다.");
            return;
        }
        player.sendMessage("§a" + formatMoneyShort(amount) + "원짜리 수표를 발행했습니다!");
    }

    private void checkLastAttacker(CommandSender sender, UUID victimUuid, String victimName) {
        AttackTicketListener.AttackLogEntry entry = AttackTicketListener.getLastAttacker(victimUuid);
        if (entry == null) {
            sender.sendMessage("§e" + victimName + "§f님을 공격한 기록이 없습니다.");
            return;
        }
        String timeAgo = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .format(java.time.Instant.ofEpochMilli(entry.timestamp).atZone(java.time.ZoneId.systemDefault()));
        sender.sendMessage("§8=================================");
        sender.sendMessage("§e" + victimName + "§f님을 마지막으로 공격한 사람: §c" + entry.attackerName);
        sender.sendMessage("§f결과: " + (entry.wasPositive ? "§a지급 " : "§c차감 ") + formatMoneyShort(entry.amount) + "원");
        sender.sendMessage("§f시각: §7" + timeAgo);
        sender.sendMessage("§8=================================");
    }

    private void checkPurchaseHistory(CommandSender sender, UUID buyerUuid, String buyerName) {
        List<TicketPurchaseLog.PurchaseEntry> entries = TicketPurchaseLog.getPurchases(buyerUuid);
        if (entries.isEmpty()) {
            sender.sendMessage("§e" + buyerName + "§f님의 공격권 구매 내역이 없습니다.");
            return;
        }

        long total = TicketPurchaseLog.getTotalSpent(buyerUuid);

        sender.sendMessage("§8=================================");
        sender.sendMessage("§e" + buyerName + "§f님의 공격권 구매 내역 (최근 " + entries.size() + "건 저장됨)");
        sender.sendMessage("§f누적 총 지출 금액: §c" + formatMoneyShort(total) + "원");
        sender.sendMessage("§8---------------------------------");

        for (int i = entries.size() - 1; i >= 0; i--) {
            TicketPurchaseLog.PurchaseEntry entry = entries.get(i);
            String timeStr = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                    .format(java.time.Instant.ofEpochMilli(entry.timestamp).atZone(java.time.ZoneId.systemDefault()));
            sender.sendMessage("§7[" + entry.ticketType + "] §f지불 " + formatMoneyShort(entry.amountPaid)
                    + "원 §7→ 위력 §f" + formatMoneyShort(entry.finalPower) + "원 §8(" + timeStr + ")");
        }
        sender.sendMessage("§8=================================");
    }

    public void checkRank(CommandSender sender) {
        List<Player> onlinePlayers = new ArrayList<>(Bukkit.getOnlinePlayers());
        onlinePlayers.sort((p1, p2) -> Long.compare(bankManager.getMoney(p2.getUniqueId()), bankManager.getMoney(p1.getUniqueId())));

        sender.sendMessage("§e[ 실시간 온라인 부자 랭킹 ]");
        int rank = 1;
        for (Player p : onlinePlayers) {
            sender.sendMessage("§f" + rank + "위. §a" + p.getName() + " §f- " + formatMoneyShort(bankManager.getMoney(p.getUniqueId())) + "원");
            if (++rank > 10) break;
        }
    }

    private void sendHelpMessage(CommandSender sender) {
        sender.sendMessage("§c===============================");
        sender.sendMessage("§e/돈 §f- 내 잔고 확인");
        sender.sendMessage("§e/돈 수표 [금액] §f- 돈을 수표로 뽑기");
        sender.sendMessage("§e/돈 공격권gui §f- GUI에서 대상을 골라 공격권 발급");
        sender.sendMessage("§e/돈 마지막공격자 §f- 나를 마지막으로 공격한 사람 확인");
        sender.sendMessage("§e/돈 구매내역 §f- 내가 공격권 구매에 쓴 돈 확인 (무상 발급분 제외)");
        sender.sendMessage("§7(공격권 지불 금액 상한 200만원 - 배수 적용된 최종 위력은 더 커질 수 있음)");
        sender.sendMessage("§7(§e/돈 공격권gui§7 로 직접 뽑을 때만 5분 쿨타임 적용, 관리자 발급 명령어는 쿨타임 없음)");

        if (sender.isOp()){
            sender.sendMessage("§e[관리자] §e/돈 랭킹 §f- 부자 랭킹 확인");
            sender.sendMessage("§c[관리자] §e/돈 설정 [닉네임] [금액] §f- 돈 강제 설정");
            sender.sendMessage("§c[관리자] §e/돈 주기 [닉네임] [금액] §f- 돈 강제 지급");
            sender.sendMessage("§c[관리자] §e/돈 지불 [금액] §f- 돈 지불");
            sender.sendMessage("§c[관리자] §e/돈 공격권 [닉네임] [금액] §f- 지정 대상 공격권 발급 (본인 지급)");
            sender.sendMessage("§c[관리자] §e/돈 랜덤공격권 [금액] §f- 랜덤 대상 공격권 발급 (본인 지급)");
            sender.sendMessage("§c[관리자] §e/돈 공격권지급 [받는사람] [닉네임] [금액] §f- 지정 대상 공격권 지급 (콘솔/커맨드블럭용)");
            sender.sendMessage("§c[관리자] §e/돈 랜덤공격권지급 [받는사람] §f- 지정 대상 랜덤공격권 지급 (채팅 입력)");
            sender.sendMessage("§c[관리자] §e/돈 운영자제외 [on/off] §f- 운영자를 공격 대상에서 제외 여부 설정");
            sender.sendMessage("§c[관리자] §e/돈 대상제외 [추가/제거/목록] [닉네임] §f- 특정 유저를 개별적으로 공격 대상에서 제외");
            sender.sendMessage("§c[관리자] §e/돈 [닉네임] §f- 다른 유저 잔고 확인");
        }
        sender.sendMessage("§c===============================");
    }

    private ItemStack amountCheck(Long amount){
        FileConfiguration settings = bankManager.getSettings();
        if (settings == null) return new ItemStack(Material.PAPER);
        long t1Min = settings.getLong("cheque-items.tier1.min-amount", 100000);
        long t2Min = settings.getLong("cheque-items.tier2.min-amount", 10000);
        long t3Min = settings.getLong("cheque-items.tier3.min-amount", 1000);
        long t4Min = settings.getLong("cheque-items.tier4.min-amount", 100);

        String mat1 = settings.getString("cheque-items.tier1.material", "PAPER");
        String mat2 = settings.getString("cheque-items.tier2.material", "DIAMOND");
        String mat3 = settings.getString("cheque-items.tier3.material", "IRON_INGOT");
        String mat4 = settings.getString("cheque-items.tier4.material", "COPPER_INGOT");
        String matDef = settings.getString("cheque-items.default.material", "STONE");

        if (amount >= t1Min) return getMaterialSafely(mat1, Material.PAPER);
        if (amount >= t2Min) return getMaterialSafely(mat2, Material.DIAMOND);
        if (amount >= t3Min) return getMaterialSafely(mat3, Material.IRON_INGOT);
        if (amount >= t4Min) return getMaterialSafely(mat4, Material.COPPER_INGOT);

        return getMaterialSafely(matDef, Material.STONE);
    }

    private ItemStack getMaterialSafely(String matName, Material fallback) {
        Material mat = Material.matchMaterial(matName);
        return new ItemStack(mat != null ? mat : fallback);
    }
}