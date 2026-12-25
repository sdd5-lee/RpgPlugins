package org.farmPlugin.bankSystem;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** 수표의 모양과 문구. config.yml의 값이다. */
public final class ChequeSettings {

    /**
     * 금액이 이 값 이상이면 쓰는 아이템.
     *
     * @param id 설정 파일의 이름
     */
    record Tier(String id, long minAmount, Material material) {
    }

    /** 높은 금액부터. 설정에 적지 않았으면 이 값을 쓴다. */
    static final List<Tier> DEFAULT_TIERS = List.of(new Tier("tier1", 100_000, Material.PAPER), new Tier("tier2", 10_000, Material.DIAMOND),
            new Tier("tier3", 1_000, Material.IRON_INGOT), new Tier("tier4", 100, Material.COPPER_INGOT));
    static final Material DEFAULT_MATERIAL = Material.STONE;
    static final String DEFAULT_NAME = "&a[수표] &f{amount}&f원";

    private List<Tier> tiers = DEFAULT_TIERS;
    private Material smallest = DEFAULT_MATERIAL;
    private String name = DEFAULT_NAME;
    private List<String> lore = List.of();

    /** @return 읽은 값을 적용하는 일 */
    public Runnable read(ConfigurationSection yaml, Consumer<String> problems) {
        List<Tier> nextTiers = new ArrayList<>();
        for (Tier tier : DEFAULT_TIERS) {
            String path = "cheque-items." + tier.id();
            nextTiers.add(new Tier(tier.id(), yaml.getLong(path + ".min-amount", tier.minAmount()), material(yaml, path, tier.material(), problems)));
        }
        Material nextSmallest = material(yaml, "cheque-items.default", DEFAULT_MATERIAL, problems);
        String nextName = yaml.getString("cheque-text.name", DEFAULT_NAME);
        List<String> nextLore = List.copyOf(yaml.getStringList("cheque-text.lore"));
        return () -> {
            tiers = nextTiers;
            smallest = nextSmallest;
            name = nextName;
            lore = nextLore;
        };
    }

    private static Material material(ConfigurationSection yaml, String path, Material fallback, Consumer<String> problems) {
        String text = yaml.getString(path + ".material", fallback.name());
        Material material = Material.matchMaterial(text);
        if (material != null && material.isItem() && !material.isAir()) return material;
        problems.accept(path + ".material에 쓸 수 없는 아이템입니다: " + text);
        return fallback;
    }

    Material material(long amount) {
        for (Tier tier : tiers) if (amount >= tier.minAmount()) return tier.material();
        return smallest;
    }

    String name() {
        return name;
    }

    List<String> lore() {
        return lore;
    }
}
