package org.rpg.rpgItem.item;

import org.rpg.rpgItem.content.OptionDef;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** 랜덤 옵션을 뽑는다. */
public final class OptionRoller {

    private OptionRoller() {
    }

    /** weight에 비례해 서로 다른 옵션을 count개까지 뽑고, 무작위 비율을 0.001 단위로 정한다. */
    public static Map<String, Double> roll(List<OptionDef> candidates, int count, RandomGenerator random) {
        List<OptionDef> pool = new ArrayList<>(candidates);
        Map<String, Double> rolled = new LinkedHashMap<>();
        while (rolled.size() < count && !pool.isEmpty()) {
            OptionDef picked = pool.remove(pick(pool, random));
            rolled.put(picked.id(), random.nextInt(1001) / 1000.0);
        }
        return rolled;
    }

    private static int pick(List<OptionDef> pool, RandomGenerator random) {
        double left = random.nextDouble() * pool.stream().mapToDouble(OptionDef::weight).sum();
        for (int i = 0; i < pool.size(); i++) {
            left -= pool.get(i).weight();
            if (left < 0) return i;
        }
        return pool.size() - 1;
    }
}
