package org.rpg.rpgCore.core;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.Entry;
import org.rpg.rpgCore.api.ItemSource;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.settings.EntryType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** 이름으로 등록된 조건, 보상, 아이템. */
final class Registry {

    private final Map<String, Function<Entry, Condition>> conditions = new HashMap<>();
    private final Map<String, Function<Entry, Reward>> rewards = new HashMap<>();
    /** 설정 창에 등록한 순서대로 보인다. */
    private final Map<String, EntryType> conditionTypes = new LinkedHashMap<>();
    private final Map<String, EntryType> rewardTypes = new LinkedHashMap<>();
    private final Map<String, ItemSource> items = new HashMap<>();

    void condition(EntryType type, Function<Entry, Condition> factory) {
        put(conditions, type.id(), factory);
        conditionTypes.put(type.id(), type);
    }

    void reward(EntryType type, Function<Entry, Reward> factory) {
        put(rewards, type.id(), factory);
        rewardTypes.put(type.id(), type);
    }

    Collection<EntryType> conditionTypes() {
        return List.copyOf(conditionTypes.values());
    }

    Collection<EntryType> rewardTypes() {
        return List.copyOf(rewardTypes.values());
    }

    void items(String namespace, ItemSource source) {
        put(items, namespace, source);
    }

    /** 다른 모듈의 이름을 실수로 덮어쓰면 엉뚱한 보상이 나가므로 거절한다. */
    private static <T> void put(Map<String, T> map, String key, T value) {
        if (map.putIfAbsent(key, value) != null) throw new IllegalArgumentException("이미 등록된 이름입니다: " + key);
    }

    ConditionSet parseConditions(List<?> raw) {
        List<Condition> result = new ArrayList<>();
        parse(raw, conditions, "조건", (type, entry, condition) -> result.add(entry.flag("not") ? inverted(condition) : condition));
        return new ConditionSet(result);
    }

    RewardSet parseRewards(List<?> raw) {
        List<Reward> result = new ArrayList<>();
        Set<String> once = new HashSet<>();
        parse(raw, rewards, "보상", (type, entry, reward) -> {
            if (reward.needsSource() && !once.add(type)) throw new IllegalArgumentException(type + "은(는) 한 묶음에 하나만 넣을 수 있습니다");
            result.add(reward);
        });
        return new RewardSet(result);
    }

    private interface Consumer<T> {
        void accept(String type, Entry entry, T value);
    }

    private static <T> void parse(List<?> raw, Map<String, Function<Entry, T>> factories, String kind, Consumer<T> consumer) {
        if (raw == null || raw.isEmpty()) throw new IllegalArgumentException(kind + " 목록이 비어 있습니다");
        for (int i = 0; i < raw.size(); i++) {
            try {
                if (!(raw.get(i) instanceof Map<?, ?> map)) throw new IllegalArgumentException("형식이 잘못되었습니다");
                Entry entry = new Entry(map);
                String type = entry.text("type");
                Function<Entry, T> factory = factories.get(type);
                if (factory == null) throw new IllegalArgumentException("없는 " + kind + "입니다: " + type);
                consumer.accept(type, entry, factory.apply(entry));
                entry.requireAllRead();
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException((i + 1) + "번째 " + kind + ": " + e.getMessage(), e);
            }
        }
    }

    private static Condition inverted(Condition condition) {
        return new Condition() {
            @Override
            public boolean test(Player player) {
                return !condition.test(player);
            }

            @Override
            public String describe(Player player) {
                return "다음이 아니어야 함: " + condition.describe(player);
            }
        };
    }

    private interface ItemCall<T> {
        T run(ItemSource source, String name);
    }

    private <T> T withSource(String id, ItemCall<T> call) {
        int colon = id.indexOf(':');
        if (colon <= 0 || colon == id.length() - 1) throw new IllegalArgumentException("아이템 이름은 minecraft:bread처럼 적어야 합니다: " + id);
        ItemSource source = items.get(id.substring(0, colon));
        if (source == null) throw new IllegalArgumentException("아이템을 만들 플러그인이 없습니다: " + id);
        return call.run(source, id.substring(colon + 1));
    }

    /** 이름으로 다시 만들 수 없는 아이템이면 null. */
    String findId(ItemStack item) {
        String vanilla = null;
        for (Map.Entry<String, ItemSource> source : items.entrySet()) {
            String name = source.getValue().nameOf(item);
            if (name == null) continue;
            // 다른 플러그인이 만든 아이템의 이름이 바닐라 이름보다 정확하다
            if (source.getKey().equals(NamespacedKey.MINECRAFT)) vanilla = source.getKey() + ":" + name;
            else return source.getKey() + ":" + name;
        }
        return vanilla;
    }

    ItemStack createOne(String id) {
        ItemStack item = withSource(id, ItemSource::create);
        if (item == null) throw new IllegalArgumentException("없는 아이템입니다: " + id);
        ItemStack one = item.clone();
        one.setAmount(1);
        return one;
    }

    List<ItemStack> create(String id, int amount) {
        if (amount < 1) throw new IllegalArgumentException("개수는 1 이상이어야 합니다: " + amount);
        List<ItemStack> result = new ArrayList<>();
        ItemStack first = createOne(id);
        int size = Math.max(1, first.getMaxStackSize());
        for (int left = amount; left > 0; left -= size) {
            // 겹치지 않는 장비는 하나씩 새로 만들어 랜덤 옵션이 모두 같아지지 않게 한다
            ItemStack stack = result.isEmpty() ? first : size == 1 ? createOne(id) : first.clone();
            stack.setAmount(Math.min(size, left));
            result.add(stack);
        }
        return result;
    }

    int count(Player player, String id) {
        return withSource(id, (source, name) -> {
            int total = 0;
            for (ItemStack item : player.getInventory().getContents()) {
                if (item != null && !item.getType().isAir() && source.matches(name, item)) total += item.getAmount();
            }
            return total;
        });
    }

    boolean take(Player player, String id, int amount) {
        if (amount < 1) throw new IllegalArgumentException("개수는 1 이상이어야 합니다: " + amount);
        if (count(player, id) < amount) return false;
        return withSource(id, (source, name) -> {
            ItemStack[] contents = player.getInventory().getContents();
            int left = amount;
            for (int slot = 0; slot < contents.length && left > 0; slot++) {
                ItemStack item = contents[slot];
                if (item == null || item.getType().isAir() || !source.matches(name, item)) continue;
                int taken = Math.min(left, item.getAmount());
                left -= taken;
                if (taken == item.getAmount()) {
                    player.getInventory().setItem(slot, null);
                } else {
                    item.setAmount(item.getAmount() - taken);
                    player.getInventory().setItem(slot, item);
                }
            }
            return true;
        });
    }
}
