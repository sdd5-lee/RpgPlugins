package org.rpg.rpgSkill.link;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgSkill.skill.SkillDefinition;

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

    /** 이 스킬이 한 번 더 나가야 하면 true. 부르면 그 표시는 사라진다. */
    boolean useEcho(Player player, SkillDefinition skill);

    /** @param target 대상이 없으면 null */
    void skillCast(Player player, LivingEntity target);

    void dodged(Player player);
}
