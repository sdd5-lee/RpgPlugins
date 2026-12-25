package org.rpg.rpgCore.core;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.api.ItemSource;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;

import java.util.function.Function;
import java.util.function.Predicate;

/** 다른 플러그인이 없어도 쓸 수 있는 조건, 보상, 아이템. */
public final class BuiltIns {

    /** 콘솔에서 실행할 명령어를 게임 안에서 넣고 고칠 수 있는 권한. */
    private static final String COMMAND_PERMISSION = "rpgcore.admin.command";
    private static final Field ITEM = Fields.item("item", "아이템", "minecraft:bread");
    private static final Field AMOUNT = Fields.integer("amount", "개수", 1, 1, 100_000);

    private BuiltIns() {
    }

    static void register(RpgCoreApi core) {
        core.registerItems(NamespacedKey.MINECRAFT, new ItemSource() {
            @Override
            public ItemStack create(String name) {
                NamespacedKey key = NamespacedKey.fromString(NamespacedKey.MINECRAFT + ":" + name);
                Material material = key == null ? null : Registry.MATERIAL.get(key);
                return material == null || !material.isItem() || material.isAir() ? null : new ItemStack(material);
            }

            /** 다른 플러그인이 만든 아이템은 재료가 같아도 바닐라 아이템으로 세지 않는다. */
            @Override
            public boolean matches(String name, ItemStack item) {
                return item.getType().getKey().getKey().equals(name)
                        && (!item.hasItemMeta() || item.getItemMeta().getPersistentDataContainer().isEmpty());
            }

            /** 이름이나 인챈트를 붙인 아이템은 이름만으로 다시 만들 수 없다. */
            @Override
            public String nameOf(ItemStack item) {
                return item.isSimilar(new ItemStack(item.getType())) ? item.getType().getKey().getKey() : null;
            }
        });

        core.registerCondition(EntryType.of("item", "아이템을 가지고 있음", Material.CHEST, ITEM, AMOUNT), entry -> {
            String id = entry.text("item");
            int amount = entry.has("amount") ? entry.amount("amount", 1) : 1;
            core.createItems(id, 1); // 없는 아이템이면 여기서 거절한다
            return condition(player -> core.countItems(player, id) >= amount,
                    player -> id + " " + amount + "개 (지금 " + core.countItems(player, id) + "개)");
        });
        core.registerCondition(EntryType.of("claimed", "보상을 받은 적 있음", Material.FILLED_MAP,
                Fields.text("source", "출처", null, "그 출처의 보상을 받았는지 봅니다.", "예: boss:volund:first")), entry -> {
            String source = entry.text("source");
            return condition(player -> core.hasClaimed(player, source), player -> source + " 보상을 받음");
        });
        core.registerCondition(EntryType.of("permission", "권한이 있음", Material.IRON_DOOR,
                Fields.text("permission", "권한", null, "예: rpgitem.forge.미드가르드")), entry -> {
            String permission = entry.text("permission");
            return condition(player -> player.hasPermission(permission), player -> permission + " 권한");
        });
        core.registerCondition(EntryType.of("not-in-combat", "전투 중이 아님", Material.WHITE_BANNER), entry -> condition(player -> !core.isInCombat(player), player -> "전투 중이 아님"));

        core.registerReward(EntryType.of("item", "아이템", Material.CHEST, ITEM, AMOUNT), entry -> {
            String id = entry.text("item");
            int amount = entry.has("amount") ? entry.amount("amount", 1) : 1;
            core.createItems(id, 1);
            return (player, context) -> core.createItems(id, amount).forEach(context::addItem);
        });
        core.registerReward(EntryType.of("command", "명령어 실행", Material.COMMAND_BLOCK,
                Fields.text("command", "명령어", null, "콘솔에서 실행합니다.", "{player}는 유저 이름, {uuid}는 UUID로 바뀝니다.")).withPermission(COMMAND_PERMISSION), entry -> {
            String text = entry.text("command");
            String command = text.startsWith("/") ? text.substring(1) : text;
            return (player, context) -> {
                String filled = command.replace("{player}", player.getName()).replace("{uuid}", player.getUniqueId().toString());
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), filled)) throw new IllegalStateException("없는 명령어입니다: " + filled);
            };
        });
        core.registerReward(EntryType.of("message", "안내 문구", Material.PAPER,
                Fields.text("text", "문구", null, "{player}는 유저 이름으로 바뀝니다.")), entry -> {
            String text = ChatColor.translateAlternateColorCodes('&', entry.text("text"));
            return (Reward) (player, context) -> player.sendMessage(text.replace("{player}", player.getName()));
        });
    }

    public static Condition condition(Predicate<Player> test, Function<Player, String> description) {
        return new Condition() {
            @Override
            public boolean test(Player player) {
                return test.test(player);
            }

            @Override
            public String describe(Player player) {
                return description.apply(player);
            }
        };
    }
}
