package org.Economy.utilityCore.nbtenchant;

import org.Economy.utilityCore.ItemGiver;
import org.Economy.utilityCore.nbtenchant.listener.EnchantAnvilListener;
import org.Economy.utilityCore.nbtenchant.manager.EnchantManager;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.StringUtil;

import java.util.*;

public class EnchantCommand implements CommandExecutor, TabCompleter {

    private final EnchantManager manager;
    private final Random random = new Random();
    EnchantAnvilListener anvilListener;

    public EnchantCommand(EnchantManager manager,EnchantAnvilListener anvilListener) {
        this.manager = manager;
        this.anvilListener = anvilListener;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }

        if (!player.isOp()) {
            player.sendMessage("§c권한이 없습니다.");
            return true;
        }

        if (args.length < 1) {
            player.sendMessage("§c사용법: /인챈트 [인챈트이름] [레벨]");
            player.sendMessage("§c랜덤 뽑기: /인챈트 랜덤");
            player.sendMessage("§c지정 랜덤: /인챈트 지정랜덤 [카테고리]");
            player.sendMessage("§c랜덤 부여: /인챈트 랜덤부여 §7(들고 있는 장비에 맞게 자동 부여)");
            player.sendMessage("§c책 뽑기: /인챈트 책 [이름] [레벨]");
            player.sendMessage("§c책 뽑기: /인챈트 랜덤책 [이름]");
            player.sendMessage("§c전체 목록: /인챈트 목록");
            return true;
        }

        if (args[0].equalsIgnoreCase("목록")) {
            showEnchantList(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("랜덤")) {
            List<EnchantManager.EnchantInfo> allEnchants = manager.getAllEnchants();
            if (allEnchants.isEmpty()) {
                player.sendMessage("§c등록된 인챈트가 없습니다.");
                return true;
            }

            EnchantManager.EnchantInfo picked = allEnchants.get(random.nextInt(allEnchants.size()));
            int randomLevel = random.nextInt(picked.maxLevel) + 1;

            giveEnchantBook(player, picked, randomLevel);
            player.sendMessage("§a무작위 인챈트 책(§d" + picked.name + " " + randomLevel + "§a)을 획득했습니다!");
            return true;
        }

        if (args[0].equalsIgnoreCase("지정랜덤")) {
            if (args.length < 2) {
                player.sendMessage("§c카테고리를 입력해주세요. (예: 무기, 도구, 방어구, 활)");
                return true;
            }

            String category = args[1];
            List<EnchantManager.EnchantInfo> filtered = new ArrayList<>();
            for (EnchantManager.EnchantInfo info : manager.getAllEnchants()) {
                if (info.category.contains(category)) {
                    filtered.add(info);
                }
            }

            if (filtered.isEmpty()) {
                player.sendMessage("§c해당 카테고리(" + category + ")에 등록된 인챈트가 없습니다.");
                return true;
            }

            EnchantManager.EnchantInfo picked = filtered.get(random.nextInt(filtered.size()));
            int randomLevel = random.nextInt(picked.maxLevel) + 1;

            giveEnchantBook(player, picked, randomLevel);
            player.sendMessage("§a[" + category + "] 카테고리의 무작위 인챈트 책(§d" + picked.name + " " + randomLevel + "§a)을 획득했습니다!");
            return true;
        }

        if (args[0].equalsIgnoreCase("랜덤부여")) {
            ItemStack heldItem = player.getInventory().getItemInMainHand();
            if (heldItem.getType().isAir()) {
                player.sendMessage("§c손에 장비(무기, 도구, 방어구, 활)를 들고 있어야 합니다.");
                return true;
            }

            String itemCategory = getItemCategory(heldItem);
            if (itemCategory.equals("기타")) {
                player.sendMessage("§c이 아이템에는 부여할 수 있는 인챈트 카테고리가 없습니다.");
                return true;
            }

            List<EnchantManager.EnchantInfo> filtered = new ArrayList<>();
            for (EnchantManager.EnchantInfo info : manager.getAllEnchants()) {
                if (info.category.contains(itemCategory)) {
                    filtered.add(info);
                }
            }

            if (filtered.isEmpty()) {
                player.sendMessage("§c장비(" + itemCategory + ")에 부여할 수 있는 인챈트가 없습니다.");
                return true;
            }

            EnchantManager.EnchantInfo picked = filtered.get(random.nextInt(filtered.size()));
            int randomLevel = random.nextInt(picked.maxLevel) + 1;

            manager.applyCustomEnchant(heldItem, picked.name, randomLevel);
            player.sendMessage("§a손에 든 장비에 §d" + picked.name + " " + randomLevel + "§a 인챈트가 부여되었습니다!");
            return true;
        }
        if (args[0].equalsIgnoreCase("강화부여")) {
            if (args.length < 3) {
                player.sendMessage("§c사용법: /인챈트 강화부여 [인챈트이름] [레벨]");
                return true;
            }
            // ⚠️ 의도적으로 maxLevel 캡을 걸지 않음 — 한계돌파용 명령어
            String enchantName = args[1];
            ItemStack heldItem = player.getInventory().getItemInMainHand();

            if (heldItem.getType().isAir()) {
                player.sendMessage("§c손에 아이템을 들고 있어야 합니다.");
                return true;
            }

            if (!manager.isValidEnchant(enchantName)) {
                player.sendMessage("§c존재하지 않는 커스텀 인챈트입니다. §7(/인챈트 목록 으로 확인)");
                return true;
            }

            int targetLevel;
            try {
                targetLevel = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                player.sendMessage("§c레벨은 숫자로 입력해야 합니다.");
                return true;
            }

            manager.applyCustomEnchant(heldItem, enchantName, targetLevel);
            player.sendMessage("§a성공적으로 무기에 §d" + enchantName + " " + targetLevel + "§a 인챈트를 부여했습니다!");

            return true;
        }
        if (args[0].equalsIgnoreCase("랜덤책")) {
            if (args.length < 2) {
                player.sendMessage("§c사용법: /인챈트 랜덤책 [인챈트이름]");
                return true;
            }
            String targetName = args[1];
            if (!manager.isValidEnchant(targetName)) {
                player.sendMessage("§c존재하지 않는 인챈트입니다.");
                return true;
            }


            int maxLvl = manager.getMaxLevel(targetName);

            int targetLevel = random.nextInt(maxLvl) + 1;

            EnchantManager.EnchantInfo targetInfo = null;
            for (EnchantManager.EnchantInfo info : manager.getAllEnchants()) {
                if (info.name.equals(targetName)) {
                    targetInfo = info;
                    break;
                }
            }

            if (targetInfo != null) {
                giveEnchantBook(player, targetInfo, targetLevel);
                player.sendMessage("§a§d" + targetInfo.name + " " + targetLevel + "§a 인챈트 책을 획득했습니다!");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("책")) {
            if (args.length < 3) {
                player.sendMessage("§c사용법: /인챈트 책 [인챈트이름] [레벨]");
                return true;
            }

            String targetName = args[1];
            if (!manager.isValidEnchant(targetName)) {
                player.sendMessage("§c존재하지 않는 인챈트입니다.");
                return true;
            }

            int targetLevel;
            try {
                targetLevel = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                player.sendMessage("§c레벨은 숫자로 입력해야 합니다.");
                return true;
            }

            int maxLvl = manager.getMaxLevel(targetName);
            if (targetLevel > maxLvl) targetLevel = maxLvl;

            EnchantManager.EnchantInfo targetInfo = null;
            for (EnchantManager.EnchantInfo info : manager.getAllEnchants()) {
                if (info.name.equals(targetName)) {
                    targetInfo = info;
                    break;
                }
            }

            if (targetInfo != null) {
                giveEnchantBook(player, targetInfo, targetLevel);
                player.sendMessage("§a§d" + targetInfo.name + " " + targetLevel + "§a 인챈트 책을 획득했습니다!");
            }
            return true;
        }
        if (args[0].equalsIgnoreCase("제거")) {
            ItemStack heldItem = player.getInventory().getItemInMainHand();
            if (heldItem.getType().isAir()) {
                player.sendMessage("§c손에 인챈트를 제거할 장비를 들고 있어야 합니다.");
                return true;
            }
            if (manager.getAllCustomEnchantsOnItem(heldItem).isEmpty()) {
                player.sendMessage("§c제거할 커스텀 인챈트가 없습니다.");
                return true;
            }
            manager.removeAllCustomEnchants(heldItem);
            player.sendMessage("§a장비의 모든 커스텀 인챈트가 완전히 제거되었습니다.");
            return true;
        }

        if (args[0].equalsIgnoreCase("분리")) {
            ItemStack heldItem = player.getInventory().getItemInMainHand();
            if (heldItem.getType().isAir()) {
                player.sendMessage("§c손에 인챈트를 분리할 장비를 들고 있어야 합니다.");
                return true;
            }

            Map<String, Integer> enchants = manager.getAllCustomEnchantsOnItem(heldItem);
            if (enchants.isEmpty()) {
                player.sendMessage("§c분리할 커스텀 인챈트가 없습니다.");
                return true;
            }

            // 분리된 인챈트 책 생성 후 지급 -> 기존 아이템 인챈트 제거
            ItemStack book = manager.createMultiEnchantBook(enchants);
            ItemGiver.give(player, book, "인챈트 책");
            manager.removeAllCustomEnchants(heldItem);

            player.sendMessage("§a장비에서 인챈트를 분리하여 책으로 만들었습니다!");
            return true;
        }

        if (args[0].equalsIgnoreCase("모루")) {
            player.sendMessage("§a커스텀 모루 창을 엽니다.");
            anvilListener.openAnvil(player); // 직접 메서드를 호출하여 인벤토리를 엽니다.
            return true;
        }


        String enchantName = args[0];
        ItemStack heldItem = player.getInventory().getItemInMainHand();

        if (heldItem.getType().isAir()) {
            player.sendMessage("§c손에 아이템을 들고 있어야 합니다.");
            return true;
        }

        if (!manager.isValidEnchant(enchantName)) {
            player.sendMessage("§c존재하지 않는 커스텀 인챈트입니다. §7(/인챈트 목록 으로 확인)");
            return true;
        }

        int maxLevel = manager.getMaxLevel(enchantName);
        int targetLevel;

        if (args.length == 1) {
            int currentLevel = manager.getEnchantLevel(heldItem, enchantName);
            targetLevel = currentLevel + 1;
        } else {
            try {
                targetLevel = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                player.sendMessage("§c레벨은 숫자로 입력해야 합니다.");
                return true;
            }
        }

        if (targetLevel > maxLevel) {
            targetLevel = maxLevel;
            player.sendMessage("§e해당 인챈트의 최대 레벨(" + maxLevel + ")로 조정되었습니다.");
        }

        manager.applyCustomEnchant(heldItem, enchantName, targetLevel);
        player.sendMessage("§a성공적으로 무기에 §d" + enchantName + " " + targetLevel + "§a 인챈트를 부여했습니다!");

        return true;
    }

    private void showEnchantList(Player player) {
        player.sendMessage("§6§l===== 커스텀 인챈트 목록 =====");
        for (EnchantManager.EnchantInfo info : manager.getAllEnchants()) {
            player.sendMessage(String.format(
                    "§7[%s] §f- §d%s §f- §e%d §f- §7%s",
                    info.category, info.name, info.maxLevel, info.description
            ));
        }
        player.sendMessage("§6§l=============================");
    }

    private void giveEnchantBook(Player player, EnchantManager.EnchantInfo info, int level) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();

        if (meta != null) {
            meta.setDisplayName("§d인챈트책");
            List<String> lore = new ArrayList<>();
            lore.add("§f이름 : §d" + info.name);
            lore.add("§f레벨 : §e" + level);
            lore.add("§f설명 : §7" + info.description);
            meta.setLore(lore);

            NamespacedKey nameKey = new NamespacedKey("utilitycore", "book_enchant_name");
            NamespacedKey levelKey = new NamespacedKey("utilitycore", "book_enchant_level");

            meta.getPersistentDataContainer().set(nameKey, PersistentDataType.STRING, info.name);
            meta.getPersistentDataContainer().set(levelKey, PersistentDataType.INTEGER, level);

            book.setItemMeta(meta);
        }
        ItemGiver.give(player, book, "인챈트 책");
    }

    private String getItemCategory(ItemStack item) {
        String weapon = EnchantManager.rpgWeaponType(item);
        if (weapon != null) return weapon.equals("bow") ? "활" : weapon.equals("shield") ? "방어구" : "무기";
        String name = item.getType().name();
        if (name.endsWith("_SWORD") || name.endsWith("_AXE") && !name.equals("PICKAXE")) return "무기";
        if (name.equals("BOW") || name.equals("CROSSBOW")) return "활";
        if (name.endsWith("_PICKAXE") || name.endsWith("_SHOVEL") || name.endsWith("_HOE") || name.equals("SHEARS")) return "도구";
        if (name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE") || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS")) return "방어구";
        return "기타";
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        List<String> commands = new ArrayList<>();

        if (args.length == 1) {
            commands.addAll(Arrays.asList("랜덤", "지정랜덤", "랜덤부여", "랜덤책", "책", "강화부여", "목록","제거", "분리", "모루"));
            for (EnchantManager.EnchantInfo info : manager.getAllEnchants()) {
                commands.add(info.name);
            }
            StringUtil.copyPartialMatches(args[0], commands, completions);
        }
        else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("지정랜덤")) {
                commands.addAll(Arrays.asList("무기", "도구", "방어구", "활"));
                StringUtil.copyPartialMatches(args[1], commands, completions);
            }
            else if (args[0].equalsIgnoreCase("책") || args[0].equalsIgnoreCase("강화부여") || args[0].equalsIgnoreCase("랜덤책")) {
                for (EnchantManager.EnchantInfo info : manager.getAllEnchants()) {
                    commands.add(info.name);
                }
                StringUtil.copyPartialMatches(args[1], commands, completions);
            }
            else if (manager.isValidEnchant(args[0])) {
                int max = manager.getMaxLevel(args[0]);
                for (int i = 1; i <= max; i++) commands.add(String.valueOf(i));
                StringUtil.copyPartialMatches(args[1], commands, completions);
            }
        }
        else if (args.length == 3 && args[0].equalsIgnoreCase("책")) {
            // 책은 실제로 maxLvl에서 캡이 걸리니 그대로 제안
            if (manager.isValidEnchant(args[1])) {
                int max = manager.getMaxLevel(args[1]);
                for (int i = 1; i <= max; i++) commands.add(String.valueOf(i));
                StringUtil.copyPartialMatches(args[2], commands, completions);
            }
        }
        else if (args.length == 3 && args[0].equalsIgnoreCase("강화부여")) {
            // ⚠️ 강화부여는 maxLevel 캡이 없는 한계돌파용 명령어라
            // 여기서 1~maxLvl로만 제안하면 "그게 한계"라는 착각을 줌.
            // maxLvl을 넘는 값도 후보로 보여줘서 자유롭게 입력 가능함을 드러냄.
            if (manager.isValidEnchant(args[1])) {
                int max = manager.getMaxLevel(args[1]);
                int suggestUpTo = max * 2; // 한계돌파 예시로 max의 2배까지 노출 (원하는 배수로 조정 가능)
                for (int i = 1; i <= suggestUpTo; i++) commands.add(String.valueOf(i));
                StringUtil.copyPartialMatches(args[2], commands, completions);
            }
        }

        Collections.sort(completions);
        return completions;
    }
}