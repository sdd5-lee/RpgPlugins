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

import java.util.function.Function;
import java.util.function.Predicate;

/** 다른 플러그인이 없어도 쓸 수 있는 조건, 보상, 아이템. */
public final class BuiltIns {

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
        });

        core.registerCondition("item", entry -> {
            String id = entry.text("item");
            int amount = entry.has("amount") ? entry.amount("amount", 1) : 1;
            core.createItems(id, 1); // 없는 아이템이면 여기서 거절한다
            return condition(player -> core.countItems(player, id) >= amount,
                    player -> id + " " + amount + "개 (지금 " + core.countItems(player, id) + "개)");
        });
        core.registerCondition("claimed", entry -> {
            String source = entry.text("source");
            return condition(player -> core.hasClaimed(player, source), player -> source + " 보상을 받음");
        });
        core.registerCondition("permission", entry -> {
            String permission = entry.text("permission");
            return condition(player -> player.hasPermission(permission), player -> permission + " 권한");
        });
        core.registerCondition("not-in-combat", entry -> condition(player -> !core.isInCombat(player), player -> "전투 중이 아님"));

        core.registerReward("item", entry -> {
            String id = entry.text("item");
            int amount = entry.has("amount") ? entry.amount("amount", 1) : 1;
            core.createItems(id, 1);
            return (player, context) -> core.createItems(id, amount).forEach(context::addItem);
        });
        core.registerReward("command", entry -> {
            String text = entry.text("command");
            String command = text.startsWith("/") ? text.substring(1) : text;
            return (player, context) -> {
                String filled = command.replace("{player}", player.getName()).replace("{uuid}", player.getUniqueId().toString());
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), filled)) throw new IllegalStateException("없는 명령어입니다: " + filled);
            };
        });
        core.registerReward("message", entry -> {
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
