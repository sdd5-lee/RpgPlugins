package org.rpg.rpgItem.content;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgStat.api.StatModifier;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** 설정 파일에 적힌 아이템 하나. */
public sealed interface ItemDef {

    String id();

    String name();

    Grade grade();

    List<String> lore();

    /**
     * @param weaponType 무기나 방패가 아니면 null
     * @param effects    고유 효과. 전설과 신화가 아니면 비어 있다
     * @param model      리소스팩의 아이템 모델. 없으면 null
     */
    record Equipment(String id, String name, Material material, Grade grade, EquipSlot slot, WeaponType weaponType,
                     int level, int requiredLevel, List<StatModifier> stats, List<EffectDef> effects, List<String> lore,
                     String model, boolean glow) implements ItemDef {
    }

    /**
     * @param custom    게임에서 등록한 재료면 원본 아이템, 설정 파일의 재료면 null
     * @param bossShard 보스 조각. 제작이나 분해로는 만들 수 없다
     */
    record MaterialItem(String id, String name, Material material, Grade grade, List<String> lore, String model,
                        boolean glow, boolean bossShard, ItemStack custom) implements ItemDef {
    }

    /**
     * 룬. 넣는 장비에 따라 인챈트 하나가 되고, 단계가 인챈트의 레벨이 된다.
     *
     * @param kind       단계를 뺀 룬의 이름. 한 장비에 같은 종류는 하나만 넣는다
     * @param enchants   넣는 곳마다 붙는 UtilityCore 인챈트. 넣을 수 없는 곳은 없다
     * @param armorSlots 방어구 중 넣을 수 있는 부위
     */
    record Rune(String id, String kind, int tier, String name, Material material, Grade grade, List<String> lore,
                String model, boolean glow, Map<RuneTarget, String> enchants, Set<EquipSlot> armorSlots)
            implements ItemDef {

        public static final int MAX_TIER = 5;

        public static String id(String kind, int tier) {
            return kind + "_" + tier;
        }

        /** 이 장비에 넣으면 붙는 인챈트. 넣을 수 없으면 null. */
        public String enchantFor(Equipment equipment) {
            RuneTarget target = RuneTarget.of(equipment);
            if (target == RuneTarget.ARMOR && !armorSlots.contains(equipment.slot())) return null;
            return enchants.get(target);
        }
    }
}
