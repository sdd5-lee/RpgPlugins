package org.rpg.rpgItem.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 다른 플러그인이 쓰는 창구. {@code Bukkit.getServicesManager().load(RpgItemApi.class)}로 얻는다.
 * 모든 메서드는 메인 스레드에서만 부른다.
 */
public interface RpgItemApi {

    /** 장비, 재료, 룬의 이름 전체. */
    Set<String> getIds();

    /** 장비는 하나마다 옵션을 새로 뽑고, 재료와 룬은 최대 개수로 나눠 담는다. 없는 이름이면 빈 목록. */
    List<ItemStack> createItems(String id, int amount);

    /** 옵션을 뽑지 않은 견본. 창에 보여 줄 때만 쓰고 유저에게 주지 않는다. 없는 이름이면 null. */
    ItemStack createSample(String id);

    /** 하나마다 옵션이 다른 장비의 이름이면 true. 재료와 룬은 false. */
    boolean isEquipment(String id);

    /** RpgItem 아이템이 아니면 null. */
    String getId(ItemStack item);

    /** 등급을 알 수 없으면 null. */
    Grade getGrade(ItemStack item);

    /** 무기 종류의 이름. 예: "sword", "staff". 무기가 아니면 null. */
    String getWeaponType(ItemStack item);

    /** 무기 종류의 이름과 보여 줄 이름. 예: "sword"와 "검" */
    Map<String, String> getWeaponTypes();

    /** 필요 레벨을 채웠는지. RPG 장비가 아니면 true. */
    boolean isUsable(Player player, ItemStack item);

    /** 장비 하나를 거래할 수 없게 묶는다. 버리거나 남에게 주거나 팔 수 없고, 분해해도 아무것도 받지 못한다. RPG 장비가 아니면 그대로 둔다. */
    void bind(ItemStack item);

    /** 거래할 수 없게 묶은 장비면 true. */
    boolean isBound(ItemStack item);

    /** 지금 작동하는 고유 효과의 이름. */
    Set<String> getActiveEffects(Player player);

    /**
     * 고유 효과의 발동 상황을 알린다. 공격, 피격, 처치는 RpgItem이 스스로 알아채므로
     * 스킬 사용("skill-cast")과 회피("dodge")만 부르면 된다.
     *
     * @param target 대상이 없으면 null
     */
    void trigger(Player player, String trigger, LivingEntity target);

    /** 고유 효과가 남긴 표시가 있으면 지우고 true. 예: "skill-echo" */
    boolean consumeMark(Player player, String mark);
}
