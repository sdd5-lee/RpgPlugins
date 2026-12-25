package org.rpg.rpgMob.mob;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * 몬스터에 적어 두는 정보. 스탯은 적지 않고 물어볼 때마다 계산하므로, 설정을 고치면 이미 나온 몬스터에도 적용된다.
 *
 * @param health  최대 체력에 곱하는 값
 * @param rewards 경험치와 전리품을 주는지
 * @param ground  태어난 사냥터. 없으면 null
 */
public record MobMark(String id, int level, double health, boolean rewards, String ground) {

    private static final NamespacedKey ID = new NamespacedKey("rpgmob", "id");
    private static final NamespacedKey LEVEL = new NamespacedKey("rpgmob", "level");
    private static final NamespacedKey HEALTH = new NamespacedKey("rpgmob", "health");
    private static final NamespacedKey REWARDS = new NamespacedKey("rpgmob", "rewards");
    private static final NamespacedKey GROUND = new NamespacedKey("rpgmob", "ground");

    /** RPG 몬스터가 아니면 null. */
    public static MobMark read(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        String id = data.get(ID, PersistentDataType.STRING);
        if (id == null) return null;
        return new MobMark(id, data.getOrDefault(LEVEL, PersistentDataType.INTEGER, 1), data.getOrDefault(HEALTH, PersistentDataType.DOUBLE, 1.0),
                data.getOrDefault(REWARDS, PersistentDataType.BYTE, (byte) 1) != 0, data.get(GROUND, PersistentDataType.STRING));
    }

    public void write(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        data.set(ID, PersistentDataType.STRING, id);
        data.set(LEVEL, PersistentDataType.INTEGER, level);
        data.set(HEALTH, PersistentDataType.DOUBLE, health);
        data.set(REWARDS, PersistentDataType.BYTE, (byte) (rewards ? 1 : 0));
        if (ground == null) data.remove(GROUND);
        else data.set(GROUND, PersistentDataType.STRING, ground);
    }
}
