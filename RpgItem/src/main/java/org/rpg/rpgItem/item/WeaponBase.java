package org.rpg.rpgItem.item;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.content.WeaponType;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 모든 무기의 바탕인 막대기에, 바닐라의 방패와 창과 검이 하던 일을 무기 종류에 맞게 붙인다.
 * 활은 좌클릭으로 쏘므로(RpgSkill) 당기는 기능을 붙이지 않는다. 창의 우클릭 돌진도 스킬과 겹쳐서 붙이지 않는다.
 */
final class WeaponBase {

    /** 휩쓸기가 있는 무기 종류. 피해는 RpgStat이 준다. */
    private static final Set<String> SWEEPING = Set.of("sword", "greatsword");
    private static final String STAB = "attack_animation={type:\"stab\",duration:19}";
    /** 붙이는 기능. 값은 마인크래프트 26.3의 방패, 철 창과 같다. */
    private static final Map<String, List<String>> COMPONENTS = Map.of(
            "shield", List.of("blocks_attacks={block_delay_seconds:0.25f,item_damage:{threshold:3.0f,base:1.0f,factor:1.0f},"
                    + "bypassed_by:\"#minecraft:bypasses_shield\",block_sound:\"minecraft:item.shield.block\",disabled_sound:\"minecraft:item.shield.break\"}"),
            "spear", List.of("piercing_weapon={sound:\"minecraft:item.spear.attack\",hit_sound:\"minecraft:item.spear.hit\"}",
                    "attack_range={min_reach:2.0f,max_reach:4.5f,min_creative_reach:2.0f,max_creative_reach:6.5f,hitbox_margin:0.125f,mob_factor:0.5f}",
                    STAB, "minimum_attack_charge=1.0f", "damage_type=\"minecraft:spear\""));

    private WeaponBase() {
    }

    static boolean sweeps(WeaponType type) {
        return SWEEPING.contains(type.id());
    }

    private static String remove(String component) {
        // 휘두르는 동작은 모든 아이템에 있어서 지우면 안 되고 기본값으로 되돌린다
        return component.equals(STAB) ? "attack_animation={}" : "!" + component.substring(0, component.indexOf('='));
    }

    /** 이 무기 종류의 기능을 붙이고 다른 종류의 기능은 뗀다. 막대기로 바꾼 뒤에 부른다. */
    @SuppressWarnings("deprecation") // ItemMeta로 고치는 메서드가 Spigot에만 있고 Paper에는 없다
    static void apply(ItemStack item, WeaponType type) {
        StringBuilder text = new StringBuilder();
        COMPONENTS.forEach((id, components) -> components.forEach(component -> text.append(text.isEmpty() ? "[" : ",")
                .append(id.equals(type.id()) ? component : remove(component))));
        Bukkit.getUnsafe().modifyItemStack(item, text.append(']').toString());
    }
}
