package org.Economy.utilityCore.nbtenchant.manager;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class EnchantManager {

    private final JavaPlugin plugin;
    private final Map<String, EnchantInfo> enchants = new LinkedHashMap<>();
    private static final NamespacedKey OWN_LORE_KEY = new NamespacedKey("utilitycore", "ench_lore_lines");
    private static final String LINE_DELIM = "\u0000"; // 저장용 구분자, 화면엔 절대 안 나감 (PDC 내부 데이터일 뿐)
    private final Set<String> refreshExcluded = new HashSet<>();

    public EnchantManager(JavaPlugin plugin) {
        this.plugin = plugin;
        registerEnchants();
    }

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
        register("파괴의힘", 5, "destructive_power", "무기", "레벨당 공격력 +3.0 증가");
        register("상위날카로움", 5, "adv_sharpness", "무기", "기존 날카로움의 2배 피해량 증가 (레벨당 공격력 +2.0)");
        register("흡혈", 3, "lifesteal", "무기", "가한 피해량의 10% x 레벨만큼 체력 회복");
        register("쇠약", 3, "weakness", "무기", "적중 시 대상에게 나약함 효과 부여");
        register("서리일격", 3, "frost_strike", "무기", "적중 시 대상에게 구속 효과 부여");
        register("처형", 1, "execute", "무기", "대상 체력이 15% 이하면 100 데미지 추가 고정피해");
        register("탐욕의일격", 5, "greed_strike", "무기", "처치 시 레벨당 20% 확률로 드롭 2배 (최대 100%)");
        register("상위약탈", 3, "advanced_looting", "무기", "몬스터 처치 시 드롭 아이템 개수 추가 증가");
        register("학살", 3, "slaughter", "무기", "몬스터 처치 시 레벨에 따라 힘/신속/재생 버프 획득");
        register("광란", 3, "frenzy", "무기", "무기 기본 공격 속도 레벨당 30% 증가");
        register("단두대", 3, "guillotine", "무기", "바닐라 몹 처치 시 10/15/20% 확률로 머리 드롭");
        register("공명", 3, "resonance", "무기", "타격 시 반경 5칸 엔티티에게 레벨당 50/75/100% 데미지");

        register("폭발화살", 3, "explosive_arrow", "활", "화살 명중 시 화살 데미지 비례 광역 폭발 발생");
        register("저격수", 1, "sniper", "활", "화살 중력 무시, 속도 2배, 적중 시 헤드샷(치명타) 판정");
        register("상위힘", 5, "adv_power", "활", "기존 힘(Power) 인챈트 데미지 증가 효율 2배 증폭");
        register("화살의창조자", 1, "arrow_creator", "활", "화살 1개 이상 시 소모 없이 무한 발사 (포션 화살 포함)");

        register("망치", 1, "hammer", "도구", "돌 또는 심층암 채굴 시 3x3 범위로 함께 채굴");
        register("벌목꾼", 3, "lumberjack", "도구", "원목 채굴 시 연결된 나무 파괴 (레벨당 +10개, 최대 30개)");
        register("자연의순환", 1, "nature_cycle", "도구", "나뭇잎 파괴 시 연결된 나뭇잎 연쇄 파괴 (최대 100개)");
        register("용광로의손길", 1, "smelting_touch", "도구", "채굴한 광석을 자동으로 제련해서 획득");
        register("광맥의축복", 3, "ore_blessing", "도구", "광물 채굴 시 레벨당 15% 확률로 50% 추가 획득");
        register("신의축복[광맥]", 4, "god_ore_blessing", "도구", "광맥의 축복 강화판 (레벨당 15% 확률로 100% 추가 획득)");
        register("벌목의축복", 3, "timber_blessing", "도구", "원목 채벌 시 레벨당 15% 확률로 50% 추가 획득");
        register("신의축복[벌목]", 4, "god_timber_blessing", "도구", "벌목의 축복 강화판 (레벨당 15% 확률로 100% 추가 획득)");
        register("광맥파괴", 1, "vein_miner", "도구", "바닐라 광물 채굴 시 인접한 동일 광물 연쇄 파괴");
        register("상위효율", 5, "adv_efficiency", "도구", "기존 효율(Efficiency) 파괴 속도 증가치 2배 증폭");
        register("상위행운", 5, "adv_fortune", "도구", "바닐라 행운 드롭 확률 및 개수 증폭");
        register("장인의손놀림", 1, "artisan_hands", "도구", "기본 블록 채굴 속도 30% 증가");
        register("성급한손놀림", 3, "haste_hands", "도구", "블록 채굴 시 10/20/30% 확률로 성급함 10 버프 (쿨타임 30초)");
        register("효율=공격력", 3, "efficiency_to_damage", "도구", "곡괭이 채굴 스탯의 75/100/150%를 근접 공격력으로 전환");
        register("수확의낫", 3, "harvest_scythe", "도구", "작물 수확 시 범위 수확(3x1 ~ 5x3) / 우클릭 자동심기");
        register("작물=뼈", 3, "crop_to_bone", "도구", "작물 수확 시 20/30/40% 확률로 뼛가루 즉시 획득");
        register("양의축복", 5, "sheep_blessing", "도구", "가위로 양털을 깎을 때 레벨당 20% 확률로 추가 양털 획득");

        register("거인의생명력", 5, "giant_vitality", "방어구", "레벨당 최대 체력 +4.0(하트 2개) 증가");
        register("철갑", 5, "iron_armor", "방어구", "레벨당 방어력 +1.0 증가");
        register("상위보호", 5, "adv_protection", "방어구", "기존 보호의 2배 (레벨당 방어력 +2.0, 강인함 +1.0)");
        register("바람의걸음", 3, "wind_step", "방어구", "레벨당 이동속도 30% 증가");
        register("재생의기운", 3, "regeneration", "방어구", "흉갑 착용 시 지속적인 재생 효과 부여");
        register("기다란팔", 3, "long_reach", "방어구", "블록 상호작용 사거리 연장 (레벨당 +1.0블록)");
        register("올빼미의눈", 1, "owl_eye", "방어구", "착용 시 야간 투시 효과 적용");
        register("도약", 3, "leap", "방어구", "착용 시 점프 강화 효과 부여 (최고 레벨만 적용)");
        register("물의축복", 3, "water_blessing", "방어구", "물속에 있을 때 돌고래의 축복과 신속 효과 부여");
        register("농사의축복", 5, "farming_blessing", "도구/방어구", "주변 작물 자동 성장 (레벨에 따라 범위 및 쿨다운 단축)");
        register("신의축복[농사]", 4, "god_farming_blessing", "도구/방어구", "농사의 축복 강화판 (쿨다운 추가 단축)");
        register("자석", 3, "magnet", "방어구", "반경(레벨*5) 내 아이템을 발밑 바로 아래로 자동 흡수");
        register("바다의위장술", 1, "ocean_camouflage", "방어구", "낚싯대 착용 시 반경 30블록 적대적 몹 인식 완전 차단");
    }

    private void register(String name, int maxLevel, String keyId, String category, String description) {
        enchants.put(name, new EnchantInfo(name, maxLevel, keyId, category, description));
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
            case "파괴의힘" ->
                    updateSpecificAttribute(meta, Attribute.ATTACK_DAMAGE, "mod_attack", level * 3.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND);
            case "상위날카로움" ->
                    updateSpecificAttribute(meta, Attribute.ATTACK_DAMAGE, "mod_adv_attack", level * 2.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND);
            case "광란" ->
                    updateSpecificAttribute(meta, Attribute.ATTACK_SPEED, "mod_attack_speed", level * 0.3, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.MAINHAND);
            case "거인의생명력" ->
                    updateSpecificAttribute(meta, Attribute.MAX_HEALTH, "mod_health", level * 4.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ARMOR);
            case "철갑" ->
                    updateSpecificAttribute(meta, Attribute.ARMOR, "mod_armor", level * 1.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ARMOR);
            case "상위보호" -> {
                updateSpecificAttribute(meta, Attribute.ARMOR, "mod_adv_armor", level * 2.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ARMOR);
                updateSpecificAttribute(meta, Attribute.ARMOR_TOUGHNESS, "mod_adv_toughness", level * 1.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ARMOR);
            }
            case "바람의걸음" ->
                    updateSpecificAttribute(meta, Attribute.MOVEMENT_SPEED, "mod_speed", level * 0.3, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ARMOR);
            case "기다란팔" ->
                    updateSpecificAttribute(meta, Attribute.BLOCK_INTERACTION_RANGE, "mod_reach", level * 1.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ARMOR);
            case "장인의손놀림" ->
                    updateSpecificAttribute(meta, Attribute.MINING_EFFICIENCY, "mod_mining_efficiency", 0.3, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.MAINHAND);
            case "상위효율" ->
                    updateSpecificAttribute(meta, Attribute.MINING_EFFICIENCY, "mod_adv_efficiency", level * 1.0, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.MAINHAND);
            case "효율=공격력" -> {
                int vanillaEff = meta.getEnchantLevel(org.bukkit.enchantments.Enchantment.EFFICIENCY);

                NamespacedKey advEffKey = buildKey("상위효율");
                int advEff = meta.getPersistentDataContainer().getOrDefault(advEffKey, PersistentDataType.INTEGER, 0);

                double baseEffSpeed = (vanillaEff * vanillaEff) + 1.0;
                double totalEffSpeed = advEff > 0 ? (baseEffSpeed * 2.0) : baseEffSpeed;
                double multiplier = (level == 1) ? 0.75 : ((level == 2) ? 1.0 : 1.5);

                double finalExtraDamage = totalEffSpeed * multiplier;

                updateSpecificAttribute(meta, Attribute.ATTACK_DAMAGE, "mod_eff_to_damage", finalExtraDamage, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND);
            }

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

        for (EnchantInfo info : enchants.values()) {
            if (refreshExcluded.contains(info.name)) continue;
            NamespacedKey key = buildKey(info.name);
            int lvl = meta.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0);
            if (lvl > 0) {
                applyCustomEnchant(item, info.name, lvl);
            }
        }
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