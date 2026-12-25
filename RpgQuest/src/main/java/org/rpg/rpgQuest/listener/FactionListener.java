package org.rpg.rpgQuest.listener;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgQuest.content.Faction;
import org.rpg.rpgQuest.link.Mobs;
import org.rpg.rpgQuest.player.Players;
import org.rpg.rpgQuest.story.StoryService;

/** 고른 종족의 몬스터와 유저는 서로 싸우지 않는다. */
public final class FactionListener implements Listener {

    private final RpgCoreApi core;
    private final Players players;
    private final StoryService story;
    private final Mobs mobs;

    public FactionListener(RpgCoreApi core, Players players, StoryService story, Mobs mobs) {
        this.core = core;
        this.players = players;
        this.story = story;
        this.mobs = mobs;
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && areFriends(player, event.getEntity())) event.setCancelled(true);
    }

    // RpgStat이 피해를 계산하고 RpgMob이 주인을 정하기 전에 막는다
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        // 화살과 스킬도 쏜 쪽으로 찾는다
        Entity attacker = event.getDamageSource().getCausingEntity();
        if (attacker == null) attacker = event.getDamager();
        if (attacker instanceof Player player && areFriends(player, event.getEntity())) {
            event.setCancelled(true);
            core.sendNotice(player, "§e[세계] §f" + story.faction(player).name() + "은(는) 같은 편이라 공격할 수 없습니다.");
        } else if (event.getEntity() instanceof Player player && areFriends(player, attacker)) {
            event.setCancelled(true);
        }
    }

    private boolean areFriends(Player player, Entity mob) {
        if (!players.isLoaded(player)) return false;
        Faction faction = story.faction(player);
        if (faction == null) return false;
        String id = mobs.idOf(mob);
        return id != null && faction.mobs().contains(id);
    }
}
