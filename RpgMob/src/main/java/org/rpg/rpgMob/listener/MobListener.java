package org.rpg.rpgMob.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgMob.content.DefinitionStore;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.mob.MobMark;
import org.rpg.rpgMob.mob.MobSpawns;
import org.rpg.rpgMob.mob.Owners;
import org.rpg.rpgMob.reward.KillRewards;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;

import java.util.List;

/** 몬스터가 맞고, 죽고, 사라질 때를 처리한다. */
public final class MobListener implements Listener {

    private final Plugin plugin;
    private final DefinitionStore<MobDef> mobs;
    private final MobSpawns spawns;
    private final Owners owners;
    private final KillRewards rewards;

    public MobListener(Plugin plugin, DefinitionStore<MobDef> mobs, MobSpawns spawns, Owners owners, KillRewards rewards) {
        this.plugin = plugin;
        this.mobs = mobs;
        this.spawns = spawns;
        this.owners = owners;
        this.rewards = rewards;
    }

    /** 지속 피해도 건 사람이 때린 것으로 본다. 이 이벤트는 죽는 이벤트보다 먼저 온다. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(RpgDamageAppliedEvent event) {
        if (event.getDamage() <= 0 || !(event.getAttacker() instanceof Player player)) return;
        if (definition(event.getVictim()) != null && MobMark.read(event.getVictim()).rewards()) rewards.hit(event.getVictim(), player);
    }

    // 다른 플러그인이 바닐라 드롭을 늘리거나 가져가기 전에 비운다
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDropVanilla(EntityDeathEvent event) {
        if (definition(event.getEntity()) == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    // 다른 플러그인이 죽음을 취소하고 되살리면 보상을 주지 않는다
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity mob = event.getEntity();
        MobDef def = definition(mob);
        if (def == null) return;
        spawns.forget(mob.getUniqueId());
        rewards.died(mob, MobMark.read(mob), def);
    }

    /** 등록한 RPG 몬스터가 아니면 null. */
    private MobDef definition(LivingEntity entity) {
        MobMark mark = entity instanceof Player ? null : MobMark.read(entity);
        return mark == null ? null : mobs.get(mark.id());
    }

    // 길들인 늑대는 죽지 않는 한 남아서 사냥터의 몬스터 수 한도를 계속 차지한다. MythicMobs는 이것을 막지 않는다
    @EventHandler(ignoreCancelled = true)
    public void onTame(EntityTameEvent event) {
        if (definition(event.getEntity()) != null) event.setCancelled(true);
    }

    @EventHandler
    public void onRemove(EntityRemoveEvent event) {
        spawns.forget(event.getEntity().getUniqueId());
        owners.forget(event.getEntity().getUniqueId());
    }

    // RpgStat은 이 이벤트에서 몬스터에 남은 속성을 지운다. 그 뒤에 다시 계산한다
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        List<Entity> entities = List.copyOf(event.getEntities());
        Bukkit.getScheduler().runTask(plugin, () -> entities.stream().filter(Entity::isValid).forEach(spawns::loaded));
    }
}
