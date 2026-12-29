package org.rpg.rpgSkill.link;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.Map;

/** 장비와 장비의 고유 효과. RpgItem이 없으면 {@link #NONE}을 쓴다. */
public interface ItemLink {

    ItemLink NONE = new ItemLink() {
        @Override
        public boolean isWeapon(ItemStack item) {
            return false;
        }

        @Override
        public boolean isUsable(Player player, ItemStack item) {
            return true;
        }

        @Override
        public String weaponType(ItemStack item) {
            return null;
        }

        @Override
        public Map<String, String> weaponTypes() {
            return Map.of();
        }

        @Override
        public void dropKey(Player player, LivingEntity target) {
            // 고유 효과가 없다
        }

        @Override
        public boolean useEcho(Player player, SkillDefinition skill) {
            return false;
        }

        @Override
        public void skillCast(Player player, LivingEntity target) {
            // 고유 효과가 없다
        }

        @Override
        public void dodged(Player player) {
            // 고유 효과가 없다
        }
    };

    boolean isWeapon(ItemStack item);

    /** 장비의 필요 레벨을 채웠는지. */
    boolean isUsable(Player player, ItemStack item);

    /** 무기 종류의 이름. 예: "staff". RPG 무기가 아니면 null. */
    String weaponType(ItemStack item);

    /** 무기 종류의 이름과 보여 줄 이름. */
    Map<String, String> weaponTypes();

    /** 스킬에 쓴 버리기 키로도 무기의 능력이 나가게 한다. */
    void dropKey(Player player, LivingEntity target);

    /** 이 스킬이 한 번 더 나가야 하면 true. 부르면 그 표시는 사라진다. */
    boolean useEcho(Player player, SkillDefinition skill);

    /** @param target 대상이 없으면 null */
    void skillCast(Player player, LivingEntity target);

    void dodged(Player player);
}
