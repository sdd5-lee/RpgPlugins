package org.rpg.rpgMob.reward;

import org.bukkit.inventory.ItemStack;
import org.rpg.rpgMob.content.Drop;
import org.rpg.rpgMob.content.Settings;
import org.rpg.rpgMob.link.ItemNames;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** 드롭 목록에서 실제로 떨어질 아이템을 뽑는다. */
public final class LootRoller {

    private final ItemNames items;
    private final Supplier<Settings> settings;
    private final Logger logger;
    private final Set<String> warned = new HashSet<>();

    public LootRoller(ItemNames items, Supplier<Settings> settings, Logger logger) {
        this.items = items;
        this.settings = settings;
        this.logger = logger;
    }

    /**
     * @param luck 받는 사람의 행운
     * @param cut  레벨 차이로 줄어드는 비율
     */
    public List<ItemStack> roll(List<Drop> drops, double luck, double cut) {
        List<ItemStack> result = new ArrayList<>();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (Drop drop : drops) {
            if (random.nextDouble() * 100 >= chance(drop, luck, cut)) continue;
            int amount = random.nextInt(drop.min(), drop.max() + 1);
            if (drop.luck() == Drop.Luck.AMOUNT && random.nextDouble() * 100 < luck * settings.get().luckAmount()) amount++;
            String item = drop.items().get(random.nextInt(drop.items().size()));
            try {
                result.addAll(items.create(item, amount));
            } catch (IllegalArgumentException e) {
                if (warned.add(item)) logger.warning("드롭의 아이템을 만들지 못했습니다: " + item + " (" + e.getMessage() + ")");
            }
        }
        return result;
    }

    /** 행운과 레벨 차이를 적용한 확률(%). */
    public double chance(Drop drop, double luck, double cut) {
        double multiplier = drop.luck() == Drop.Luck.CHANCE ? 1 + luck * settings.get().luckRare() / 100 : 1;
        return drop.chance() * multiplier * (1 - cut);
    }
}
