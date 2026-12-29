package org.rpg.rpgSkill.link;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgSkill.skill.SkillDefinition;
import org.rpg.rpgSkill.skill.SkillType;

import java.util.Map;

/** RpgItem의 클래스를 쓰므로 그 플러그인이 있을 때만 만든다. 스킬 적중은 RpgItem이 스스로 알아챈다. */
public final class RpgItemLink implements ItemLink {

    private final RpgItemApi items;

    public RpgItemLink(RpgItemApi items) {
        this.items = items;
    }

    @Override
    public boolean isWeapon(ItemStack item) {
        return items.getWeaponType(item) != null;
    }

    @Override
    public boolean isUsable(Player player, ItemStack item) {
        return items.isUsable(player, item);
    }

    @Override
    public String weaponType(ItemStack item) {
        return items.getWeaponType(item);
    }

    @Override
    public Map<String, String> weaponTypes() {
        return items.getWeaponTypes();
    }

    @Override
    public void dropKey(Player player, LivingEntity target) {
        items.trigger(player, "drop", target);
    }

    // 한 번에 표시 하나만 쓴다. 종류가 정해진 표시를 먼저 써서 아무 스킬에나 되는 표시를 아낀다
    @Override
    public boolean useEcho(Player player, SkillDefinition skill) {
        return skill.type() == SkillType.ATTACK && items.consumeMark(player, "skill-echo-attack")
                || skill.heal() && items.consumeMark(player, "skill-echo-heal")
                || items.consumeMark(player, "skill-echo");
    }

    @Override
    public void skillCast(Player player, LivingEntity target) {
        items.trigger(player, "skill-cast", target);
    }

    @Override
    public void dodged(Player player) {
        items.trigger(player, "dodge", null);
    }
}
