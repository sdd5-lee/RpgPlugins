package org.rpg.rpgHud.view;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.rpg.rpgMob.api.MobView;
import org.rpg.rpgMob.api.RpgMobApi;

/** 체력을 보여 줄 몬스터를 가린다. RpgMob이 없어도 된다. */
public final class Monsters {

    /** 자기 체력바를 따로 가진 몬스터(던전의 보스)에 적는 표시. 값은 BYTE 1. */
    static final NamespacedKey OWN_BAR = new NamespacedKey("rpghud", "own_bar");

    private final boolean mobs = Bukkit.getPluginManager().isPluginEnabled("RpgMob");

    /** 맞으면 체력을 보여 줄지. */
    boolean isShown(LivingEntity entity) {
        return !(entity instanceof Player) && !(entity instanceof ArmorStand) && !entity.getPersistentDataContainer().has(OWN_BAR, PersistentDataType.BYTE);
    }

    /** RPG 몬스터가 나오는 서버인지. */
    boolean hasRpg() {
        return mobs;
    }

    boolean isRpg(LivingEntity entity) {
        return mobs && Link.find(entity) != null;
    }

    boolean isElite(LivingEntity entity) {
        return mobs && Link.isElite(entity);
    }

    /** RpgMob이 없을 때 읽히지 않게 따로 둔다. */
    private static final class Link {

        private static MobView find(LivingEntity entity) {
            RpgMobApi api = Bukkit.getServicesManager().load(RpgMobApi.class);
            return api == null ? null : api.getMob(entity);
        }

        private static boolean isElite(LivingEntity entity) {
            MobView view = find(entity);
            return view != null && view.elite();
        }
    }
}
