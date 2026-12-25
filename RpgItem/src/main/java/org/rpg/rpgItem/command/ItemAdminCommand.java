package org.rpg.rpgItem.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgItem.RpgItem;
import org.rpg.rpgItem.content.ContentLoader;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.craft.CustomMaterials;
import org.rpg.rpgItem.item.ItemData;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgItem.item.ItemText;

import java.util.List;

/** /장비관리. 장비, 재료, 룬을 지급하고 확인한다. */
public record ItemAdminCommand(RpgItem plugin, ItemFactory items, RpgCoreApi core, CustomMaterials customMaterials) implements TabExecutor {

    private static final String PREFIX = "§a[장비관리] ";
    private static final int MAX_AMOUNT = 2304;
    private static final List<String> SUBCOMMANDS = List.of("지급", "목록", "정보", "재료등록", "재료삭제", "리로드");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            if (!run(sender, args)) help(sender);
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c[장비관리] " + e.getMessage());
        }
        return true;
    }

    /** 형식이 맞지 않으면 false. */
    private boolean run(CommandSender sender, String[] args) {
        if (args.length == 0) return false;
        switch (args[0]) {
            case "지급" -> {
                if (args.length != 3 && args.length != 4) return false;
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) throw new IllegalArgumentException("접속하지 않은 유저입니다: " + args[1]);
                ItemDef def = plugin.content().item(args[2]);
                if (def == null) throw new IllegalArgumentException("없는 아이템입니다: " + args[2]);
                int amount = args.length == 4 ? (int) Completions.number(args[3], 1, MAX_AMOUNT) : 1;
                core.giveItems(target, items.create(def.id(), amount), "관리자 지급");
                sender.sendMessage(PREFIX + target.getName() + "에게 " + ItemText.name(plugin.content(), def) + "§a " + amount + "개를 주었습니다.");
            }
            case "목록" -> {
                String keyword = args.length > 1 ? args[1] : "";
                List<ItemDef> found = plugin.content().items().values().stream()
                        .filter(def -> def.id().contains(keyword) || def.name().contains(keyword)).toList();
                sender.sendMessage(PREFIX + found.size() + "개");
                found.forEach(def -> sender.sendMessage("§7- " + def.id() + " " + ItemText.name(plugin.content(), def)));
            }
            case "정보" -> info(CraftAdminCommand.player(sender));
            case "재료등록" -> {
                if (args.length != 2) return false;
                register(CraftAdminCommand.player(sender), args[1]);
            }
            case "재료삭제" -> {
                if (args.length != 2) return false;
                if (!customMaterials.remove(args[1])) throw new IllegalArgumentException("게임에서 등록한 재료가 아닙니다: " + args[1]);
                CraftAdminCommand.reload(plugin, sender);
            }
            case "리로드" -> CraftAdminCommand.reload(plugin, sender);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void info(Player player) {
        ItemStack held = CraftAdminCommand.held(player);
        String id = items.id(held);
        if (id == null) throw new IllegalArgumentException("RpgItem의 아이템이 아닙니다.");
        player.sendMessage(PREFIX + id + (items.def(held) == null ? " §c(설정에 없음)" : ""));
        if (items.equipment(held) == null) return;
        ItemData data = items.data(held);
        player.sendMessage("§7옵션: " + data.options());
        player.sendMessage("§7룬: " + data.runes());
    }

    private void register(Player player, String id) {
        if (!ContentLoader.isValidId(id)) throw new IllegalArgumentException("이름에는 영어 소문자, 숫자, -, _만 쓸 수 있습니다.");
        if (plugin.content().item(id) != null) throw new IllegalArgumentException("이미 있는 이름입니다: " + id);
        ItemStack held = CraftAdminCommand.held(player);
        if (items.id(held) != null) throw new IllegalArgumentException("이미 RpgItem의 아이템입니다: " + items.id(held));
        customMaterials.put(id, held);
        ItemFactory.mark(held, id);
        player.getInventory().setItemInMainHand(held);
        player.sendMessage(PREFIX + id + " 재료를 등록했습니다. 손에 든 아이템도 이 재료가 되었습니다.");
        CraftAdminCommand.reload(plugin, player);
    }

    private static void help(CommandSender sender) {
        sender.sendMessage(PREFIX + "명령어");
        sender.sendMessage("§f/장비관리 지급 <유저> <이름> [개수]");
        sender.sendMessage("§f/장비관리 목록 [검색어], 정보 §7정보는 손에 든 아이템");
        sender.sendMessage("§f/장비관리 재료등록 <이름> §7손에 든 아이템을 커스텀 재료로");
        sender.sendMessage("§f/장비관리 재료삭제 <이름>, 리로드");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String typed = args[args.length - 1];
        if (args.length == 1) return Completions.match(typed, SUBCOMMANDS);
        return Completions.match(typed, switch (args[0]) {
            case "지급" -> args.length == 2 ? Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()
                    : args.length == 3 ? List.copyOf(plugin.content().items().keySet()) : List.of();
            case "재료삭제" -> args.length == 2 ? customMaterials.ids() : List.of();
            default -> List.of();
        });
    }
}
