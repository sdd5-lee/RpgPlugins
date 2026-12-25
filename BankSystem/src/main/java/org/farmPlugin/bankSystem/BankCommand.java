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
import java.util.UUID;

public class BankCommand implements CommandExecutor, TabCompleter {
    BankManager bankManager;

    public BankCommand(BankManager bankManager){
        this.bankManager = bankManager;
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
            List<String> subCommands = new ArrayList<>(Arrays.asList("도움말", "수표"));

            if (sender.isOp()) {
                subCommands.addAll(Arrays.asList("랭킹", "주기", "설정", "지불"));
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
            if (sender.isOp() && (subCommand.equals("주기") || subCommand.equals("설정"))) {
                String currentArg = args[1].toLowerCase();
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

        if (sender.isOp()){
            sender.sendMessage("§e[관리자] §e/돈 랭킹 §f- 부자 랭킹 확인");
            sender.sendMessage("§c[관리자] §e/돈 설정 [닉네임] [금액] §f- 돈 강제 설정");
            sender.sendMessage("§c[관리자] §e/돈 주기 [닉네임] [금액] §f- 돈 강제 지급");
            sender.sendMessage("§c[관리자] §e/돈 지불 [금액] §f- 돈 지불");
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