package org.Economy.utilityCore.nbtenchant.manager;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.text.DecimalFormat;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class EnchantManager {

    private final JavaPlugin plugin;
    private final Map<String, EnchantInfo> enchants = new LinkedHashMap<>();
    private static final NamespacedKey OWN_LORE_KEY = new NamespacedKey("utilitycore", "ench_lore_lines");
    private static final String LINE_DELIM = "\u0000"; // 저장용 구분자, 화면엔 절대 안 나감 (PDC 내부 데이터일 뿐)
    /** 전투 인챈트가 예전에 아이템에 직접 붙이던 속성. 지금은 RpgStat 스탯으로 적용하므로 남아 있으면 두 번 적용된다. */
    private static final List<String> LEGACY_COMBAT_MODIFIERS = List.of("mod_attack_", "mod_adv_attack_", "mod_health_",
            "mod_armor_", "mod_adv_armor_", "mod_adv_toughness_", "mod_speed_", "mod_eff_to_damage_", "mod_mining_efficiency_");
    private final Set<String> refreshExcluded = new HashSet<>();

    private Map<EnchantValue, Double> values = Map.of();
    /** 수치가 바뀔 때마다 오른다. */
    private int revision;

    public EnchantManager(JavaPlugin plugin) {
        this.plugin = plugin;
        registerEnchants();
    }

    /**
     * 수치를 바꾸고 설명도 새로 쓴다. 이미 붙은 설명은 {@link #refreshItem}을 부를 때 바뀐다.
     *
     * @param values 기본값을 쓸 것은 뺀다
     * @return 바뀐 것이 있으면 true
     */
    public boolean setValues(Map<EnchantValue, Double> values) {
        if (values.equals(this.values)) return false;
        this.values = Map.copyOf(values);
        revision++;
        registerEnchants();
        return true;
    }

    public double getValue(EnchantValue value) {
        return values.getOrDefault(value, value.fallback());
    }

    /** 레벨마다 {@code perLevel}% 오르는 확률이 이번에 당첨됐는지. */
    public boolean roll(EnchantValue perLevel, int level) {
        return roll(0, perLevel, level);
    }

    public boolean roll(EnchantValue base, EnchantValue perLevel, int level) {
        return roll(getValue(base), perLevel, level);
    }

    private boolean roll(double base, EnchantValue perLevel, int level) {
        return level > 0 && ThreadLocalRandom.current().nextDouble(100) < base + getValue(perLevel) * level;
    }

    public int getRevision() {
        return revision;
    }

    private static final NamespacedKey RPG_WEAPON_TYPE = new NamespacedKey("rpgitem", "weapon_type");

    public static class EnchantInfo {
        public final String name;
        public final int maxLevel;
        public final String keyId;
        public final String category;
        public final String description;

        public EnchantInfo(String name, int maxLevel, String keyId, String category, String description) {
            this.name = name;
            this.maxLevel = maxLevel;
            this.keyId = keyId;
            this.category = category;
            this.description = description;
        }
    }

    private void registerEnchants() {
        register("파괴의힘", 5, "destructive_power", "무기", "레벨당 공격력 +" + text(EnchantValue.DESTRUCTIVE_POWER) + "%");
        register("상위날카로움", 5, "adv_sharpness", "무기", "레벨당 공격력 +" + text(EnchantValue.ADV_SHARPNESS) + "%");
        register("흡혈", 3, "lifesteal", "무기", "가한 피해량의 " + text(EnchantValue.LIFESTEAL) + "% x 레벨만큼 체력 회복");
        register("쇠약", 3, "weakness", "무기", "적중 시 대상에게 나약함 효과 부여");
        register("서리일격", 3, "frost_strike", "무기", "적중 시 대상에게 구속 효과 부여");
        register("처형", 1, "execute", "무기", "체력이 " + text(EnchantValue.EXECUTE_HEALTH) + "% 이하인 대상에게 주는 피해 +" + text(EnchantValue.EXECUTE_DAMAGE) + "%");
        register("탐욕의일격", 5, "greed_strike", "무기", "처치 시 레벨당 " + text(EnchantValue.GREED_STRIKE) + "% 확률로 드롭 2배 (최대 100%)");
        register("상위약탈", 3, "advanced_looting", "무기", "몬스터 처치 시 드롭 아이템 개수 추가 증가");
        register("학살", 3, "slaughter", "무기", "몬스터 처치 시 레벨에 따라 힘/신속/재생 버프 획득");
        register("광란", 3, "frenzy", "무기", "레벨당 공격 속도 +" + text(EnchantValue.FRENZY) + "%");
        register("단두대", 3, "guillotine", "무기", "바닐라 몹 처치 시 " + levels(EnchantValue.GUILLOTINE_BASE, EnchantValue.GUILLOTINE) + "% 확률로 머리 드롭");
        register("공명", 3, "resonance", "무기", "타격 시 반경 " + text(EnchantValue.RESONANCE_RADIUS) + "칸 엔티티에게 공격의 " + levels(EnchantValue.RESONANCE_BASE, EnchantValue.RESONANCE) + "% 피해");

        register("폭발화살", 3, "explosive_arrow", "활", "화살 명중 시 반경 " + text(EnchantValue.EXPLOSIVE_ARROW_RADIUS) + "칸에 화살 공격의 " + levels(EnchantValue.EXPLOSIVE_ARROW_BASE, EnchantValue.EXPLOSIVE_ARROW) + "% 폭발 피해");
        register("저격수", 1, "sniper", "활", "화살 중력 무시, 속도 2배, 적중 시 헤드샷(치명타) 판정");
        register("상위힘", 5, "adv_power", "활", "레벨당 화살 피해 +" + text(EnchantValue.ADV_POWER) + "%");
        register("화살의창조자", 1, "arrow_creator", "활", "화살 1개 이상 시 소모 없이 무한 발사 (포션 화살 포함)");

        register("망치", 1, "hammer", "도구", "돌 또는 심층암 채굴 시 3x3 범위로 함께 채굴");
        register("벌목꾼", 3, "lumberjack", "도구", "원목 채굴 시 연결된 나무 파괴 (레벨당 +10개, 최대 30개)");
        register("자연의순환", 1, "nature_cycle", "도구", "나뭇잎 파괴 시 연결된 나뭇잎 연쇄 파괴 (최대 100개)");
        register("용광로의손길", 1, "smelting_touch", "도구", "채굴한 광석을 자동으로 제련해서 획득");
        register("광맥의축복", 3, "ore_blessing", "도구", "광물 채굴 시 레벨당 " + text(EnchantValue.ORE_BLESSING) + "% 확률로 50% 추가 획득");
        register("신의축복[광맥]", 4, "god_ore_blessing", "도구", "광맥의 축복 강화판 (레벨당 " + text(EnchantValue.GOD_ORE_BLESSING) + "% 확률로 100% 추가 획득)");
        register("벌목의축복", 3, "timber_blessing", "도구", "원목 채벌 시 레벨당 " + text(EnchantValue.TIMBER_BLESSING) + "% 확률로 50% 추가 획득");
        register("신의축복[벌목]", 4, "god_timber_blessing", "도구", "벌목의 축복 강화판 (레벨당 " + text(EnchantValue.GOD_TIMBER_BLESSING) + "% 확률로 100% 추가 획득)");
        register("광맥파괴", 1, "vein_miner", "도구", "바닐라 광물 채굴 시 인접한 동일 광물 연쇄 파괴");
        register("상위효율", 5, "adv_efficiency", "도구", "기존 효율(Efficiency) 파괴 속도 증가치 2배 증폭");
        register("상위행운", 5, "adv_fortune", "도구", "바닐라 행운 드롭 확률 및 개수 증폭");
        register("장인의손놀림", 1, "artisan_hands", "도구", "기본 블록 채굴 속도 30% 증가");
        register("성급한손놀림", 3, "haste_hands", "도구", "블록 채굴 시 레벨당 " + text(EnchantValue.HASTE_HANDS) + "% 확률로 성급함 10 버프 (쿨타임 30초)");
        register("수확의낫", 3, "harvest_scythe", "도구", "작물 수확 시 범위 수확(3x1 ~ 5x3) / 우클릭 자동심기");
        register("작물=뼈", 3, "crop_to_bone", "도구", "작물 수확 시 " + levels(EnchantValue.CROP_TO_BONE_BASE, EnchantValue.CROP_TO_BONE) + "% 확률로 뼛가루 즉시 획득");
        register("양의축복", 5, "sheep_blessing", "도구", "가위로 양털을 깎을 때 레벨당 " + text(EnchantValue.SHEEP_BLESSING) + "% 확률로 추가 양털 획득");

        register("거인의생명력", 5, "giant_vitality", "방어구", "부위마다 레벨당 최대 체력 +" + text(EnchantValue.GIANT_VITALITY) + "%");
        register("철갑", 5, "iron_armor", "방어구", "부위마다 레벨당 방어력 +" + text(EnchantValue.IRON_ARMOR) + "%");
        register("상위보호", 5, "adv_protection", "방어구", "부위마다 레벨당 방어력과 마법 방어력 +" + text(EnchantValue.ADV_PROTECTION) + "%");
        register("바람의걸음", 3, "wind_step", "방어구", "부위마다 레벨당 이동 속도 +" + text(EnchantValue.WIND_STEP) + "%");
        register("재생의기운", 3, "regeneration", "방어구", "흉갑 착용 시 지속적인 재생 효과 부여");
        register("기다란팔", 3, "long_reach", "방어구", "블록 상호작용 사거리 연장 (레벨당 +1.0블록)");
        register("올빼미의눈", 1, "owl_eye", "방어구", "착용 시 야간 투시 효과 적용");
        register("도약", 3, "leap", "방어구", "착용 시 점프 강화 효과 부여 (최고 레벨만 적용)");
        register("물의축복", 3, "water_blessing", "방어구", "물속에 있을 때 돌고래의 축복과 신속 효과 부여");
        register("농사의축복", 5, "farming_blessing", "도구/방어구", "주변 작물 자동 성장 (레벨에 따라 범위 및 쿨다운 단축)");
        register("신의축복[농사]", 4, "god_farming_blessing", "도구/방어구", "농사의 축복 강화판 (쿨다운 추가 단축)");
        register("자석", 3, "magnet", "방어구", "반경(레벨*" + text(EnchantValue.MAGNET) + ") 내 아이템을 발밑 바로 아래로 자동 흡수");
        register("바다의위장술", 1, "ocean_camouflage", "방어구", "낚싯대 착용 시 반경 30블록 적대적 몹 인식 완전 차단");
    }

    private void register(String name, int maxLevel, String keyId, String category, String description) {
        enchants.put(name, new EnchantInfo(name, maxLevel, keyId, category, description));
    }

    private String text(EnchantValue value) {
        return number(getValue(value));
    }

    /** 1, 2, 3레벨의 수치. */
    private String levels(EnchantValue base, EnchantValue perLevel) {
        double first = getValue(base) + getValue(perLevel);
        return number(first) + "/" + number(first + getValue(perLevel)) + "/" + number(first + 2 * getValue(perLevel));
    }

    private static String number(double value) {
        return new DecimalFormat("0.##").format(value);
    }

    public boolean isValidEnchant(String enchantName) {
        return enchants.containsKey(enchantName);
    }

    public int getMaxLevel(String enchantName) {
        EnchantInfo info = enchants.get(enchantName);
        return info != null ? info.maxLevel : 1;
    }

    public List<EnchantInfo> getAllEnchants() {
        return new ArrayList<>(enchants.values());
    }
    public void setRefreshExcluded(String enchantName, boolean excluded) {
        if (excluded) refreshExcluded.add(enchantName);
        else refreshExcluded.remove(enchantName);
    }

    public boolean isRefreshExcluded(String enchantName) {
        return refreshExcluded.contains(enchantName);
    }

    private NamespacedKey buildKey(String enchantName) {
        EnchantInfo info = enchants.get(enchantName);
        if (info == null) {
            throw new IllegalArgumentException("등록되지 않은 인챈트: " + enchantName);
        }
        return new NamespacedKey(plugin, "ench_" + info.keyId);
    }

    private void removeCustomEnchant(ItemMeta meta, String enchantName) {
        if (!isValidEnchant(enchantName)) return;
        NamespacedKey key = buildKey(enchantName);

        if (meta.getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) {
            meta.getPersistentDataContainer().remove(key);
            rebuildEnchantLore(meta);
        }
    }

    public void applyCustomEnchant(ItemStack item, String enchantName, int level) {
        if (item == null || !item.getType().isItem()) return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        preserveVanillaAttributes(item, meta);
        removeLegacyCombatModifiers(meta);
        switch (enchantName) {
            case "신의축복[벌목]" -> removeCustomEnchant(meta, "벌목의축복");
            case "신의축복[광맥]" -> removeCustomEnchant(meta, "광맥의축복");
            case "신의축복[농사]" -> removeCustomEnchant(meta, "농사의축복");
            case "광맥의축복" -> removeCustomEnchant(meta, "신의축복[광맥]");
            case "벌목의축복" -> removeCustomEnchant(meta, "신의축복[벌목]");
            case "농사의축복" -> removeCustomEnchant(meta, "신의축복[농사]");
        }

        NamespacedKey key = buildKey(enchantName);
        meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, level);

        rebuildEnchantLore(meta);

        applySafeAttribute(meta, enchantName, level);
        item.setItemMeta(meta);
    }
    private void rebuildEnchantLore(ItemMeta meta) {
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();

        String prevJoined = meta.getPersistentDataContainer().get(OWN_LORE_KEY, PersistentDataType.STRING);
        if (prevJoined != null && !prevJoined.isEmpty()) {
            for (String line : prevJoined.split(LINE_DELIM, -1)) {
                lore.remove(line);
            }
        }

        List<String> newLines = new ArrayList<>();
        for (EnchantInfo info : enchants.values()) {
            NamespacedKey k = buildKey(info.name);
            int lvl = meta.getPersistentDataContainer().getOrDefault(k, PersistentDataType.INTEGER, 0);
            if (lvl > 0) {
                newLines.add("§d" + info.name + " " + toRoman(lvl));
                newLines.add("§7 └ " + info.description);
            }
        }

        lore.addAll(newLines);
        meta.setLore(lore);

        if (newLines.isEmpty()) {
            meta.getPersistentDataContainer().remove(OWN_LORE_KEY);
        } else {
            meta.getPersistentDataContainer().set(OWN_LORE_KEY, PersistentDataType.STRING, String.join(LINE_DELIM, newLines));
        }
    }
    private void preserveVanillaAttributes(ItemStack item, ItemMeta meta) {
        if (meta.hasAttributeModifiers()) return;
        Set<NamespacedKey> appliedKeys = new HashSet<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            try {
                var defaultModifiers = item.getType().getDefaultAttributeModifiers(slot);
                defaultModifiers.forEach((attribute, modifier) -> {
                    if (!appliedKeys.contains(modifier.getKey())) {
                        try {
                            meta.addAttributeModifier(attribute, modifier);
                            appliedKeys.add(modifier.getKey());
                        } catch (IllegalArgumentException ignored) {}
                    }
                });
            } catch (Exception e) {
            }
        }
    }

    private void applySafeAttribute(ItemMeta meta, String enchantName, int level) {
        switch (enchantName) {
            case "기다란팔" ->
                    updateSpecificAttribute(meta, Attribute.BLOCK_INTERACTION_RANGE, "mod_reach", level * 1.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ARMOR);
            case "장인의손놀림" ->
                    updateSpecificAttribute(meta, Attribute.BLOCK_BREAK_SPEED, "mod_artisan_hands", level * 0.3, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.MAINHAND);
            case "상위효율" ->
                    updateSpecificAttribute(meta, Attribute.MINING_EFFICIENCY, "mod_adv_efficiency", level * 1.0, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.MAINHAND);
        }
    }
    private void updateSpecificAttribute(ItemMeta meta, Attribute attribute, String keyPrefix, double value, AttributeModifier.Operation operation, EquipmentSlotGroup slotGroup) {
        if (meta.hasAttributeModifiers()) {
            var existing = meta.getAttributeModifiers(attribute);
            if (existing != null) {
                for (AttributeModifier mod : existing) {
                    if (mod.getKey().getKey().startsWith(keyPrefix)) {
                        meta.removeAttributeModifier(attribute, mod);
                    }
                }
            }
        }
        if (value > 0) {
            NamespacedKey uniqueKey = new NamespacedKey(plugin, keyPrefix + "_" + java.util.UUID.randomUUID().toString().substring(0, 8));
            AttributeModifier newModifier = new AttributeModifier(uniqueKey, value, operation, slotGroup);
            meta.addAttributeModifier(attribute, newModifier);
        }
    }

    /** RpgItem 무기의 종류(sword, bow, shield 등). RpgItem 무기는 바탕 아이템이 모두 같아서 아이템에 적힌 글자를 본다. 아니면 null. */
    public static String rpgWeaponType(ItemStack item) {
        return item == null || !item.hasItemMeta() ? null
                : item.getItemMeta().getPersistentDataContainer().get(RPG_WEAPON_TYPE, PersistentDataType.STRING);
    }

    public int getEnchantLevel(ItemStack item, String enchantName) {
        if (item == null || !item.hasItemMeta()) return 0;
        if (!enchants.containsKey(enchantName)) return 0;
        NamespacedKey key = buildKey(enchantName);
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0);
    }
    public void refreshItem(ItemStack item) {
        if (item == null || !item.getType().isItem()) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        // 없어진 인챈트만 붙은 아이템도 있으므로 아래 반복문과 따로 정리한다
        if (removeLegacyCombatModifiers(meta)) {
            rebuildEnchantLore(meta);
            item.setItemMeta(meta);
        }
        for (EnchantInfo info : enchants.values()) {
            if (refreshExcluded.contains(info.name)) continue;
            NamespacedKey key = buildKey(info.name);
            int lvl = meta.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0);
            if (lvl > 0) {
                applyCustomEnchant(item, info.name, lvl);
            }
        }
    }
    /** 예전 전투 속성이 남은 아이템만 새로 고친다. 매번 새로 고치면 들고 있는 아이템이 계속 바뀐다. */
    public void refreshIfLegacy(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return;
        if (removeLegacyCombatModifiers(item.getItemMeta())) refreshItem(item);
    }

    private boolean removeLegacyCombatModifiers(ItemMeta meta) {
        if (!meta.hasAttributeModifiers()) return false;
        String namespace = new NamespacedKey(plugin, "any").getNamespace();
        boolean removed = false;
        for (Map.Entry<Attribute, AttributeModifier> entry : List.copyOf(meta.getAttributeModifiers().entries())) {
            NamespacedKey key = entry.getValue().getKey();
            if (!key.getNamespace().equals(namespace) || LEGACY_COMBAT_MODIFIERS.stream().noneMatch(key.getKey()::startsWith)) continue;
            meta.removeAttributeModifier(entry.getKey(), entry.getValue());
            removed = true;
        }
        return removed;
    }

    // 장비에 부여된 모든 커스텀 인챈트를 Map으로 추출합니다.
    public Map<String, Integer> getAllCustomEnchantsOnItem(ItemStack item) {
        Map<String, Integer> map = new HashMap<>();
        if (item == null || !item.hasItemMeta()) return map;
        for (EnchantInfo info : enchants.values()) {
            NamespacedKey k = buildKey(info.name);
            int lvl = item.getItemMeta().getPersistentDataContainer().getOrDefault(k, PersistentDataType.INTEGER, 0);
            if (lvl > 0) map.put(info.name, lvl);
        }
        return map;
    }

    // 장비에서 특정 인챈트와 속성(Attribute)을 완전히 제거합니다.
    public void removeEnchantCompletely(ItemStack item, String enchantName) {
        if (item == null || !item.hasItemMeta()) return;
        ItemMeta meta = item.getItemMeta();
        if (!isValidEnchant(enchantName)) return;

        NamespacedKey key = buildKey(enchantName);
        if (meta.getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) {
            meta.getPersistentDataContainer().remove(key);
            // 기존 applySafeAttribute에 0을 넘겨주면 기존 속성만 삭제되고 새로 추가되지 않음
            applySafeAttribute(meta, enchantName, 0);
            rebuildEnchantLore(meta);
            item.setItemMeta(meta);
        }
    }

    // 장비의 모든 커스텀 인챈트를 한 번에 제거합니다.
    public void removeAllCustomEnchants(ItemStack item) {
        Map<String, Integer> map = getAllCustomEnchantsOnItem(item);
        for (String name : map.keySet()) {
            removeEnchantCompletely(item, name);
        }
    }

    // 분리된 인챈트들을 담은 '다중 인챈트 북'
    public ItemStack createMultiEnchantBook(Map<String, Integer> enchantMap) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§d인챈트 책");
            List<String> lore = new ArrayList<>();
            lore.add("§7인챈트 책");
            lore.add("§7/인챈트 모루 를 통해 다른 장비에 부여할 수 있습니다.");

            List<String> dataList = new ArrayList<>();
            for (Map.Entry<String, Integer> entry : enchantMap.entrySet()) {
                String name = entry.getKey();
                int lvl = entry.getValue();
                lore.add("§f- §d" + name + " " + toRoman(lvl));
                dataList.add(name + ":" + lvl);
            }
            meta.setLore(lore);

            // NBT에 모든 인챈트 정보를 "이름:레벨,이름:레벨" 형태의 문자열로 저장
            NamespacedKey multiKey = new NamespacedKey(plugin, "multi_enchant_data");
            meta.getPersistentDataContainer().set(multiKey, PersistentDataType.STRING, String.join(",", dataList));
            book.setItemMeta(meta);
        }
        return book;
    }
    public void refreshPlayer(org.bukkit.entity.Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            refreshItem(item);
        }
        for (ItemStack item : player.getInventory().getArmorContents()) {
            refreshItem(item);
        }
    }
    private String toRoman(int number) {
        return switch (number) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(number);
        };
    }
}