package org.rpg.rpgItem.equip;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;
import org.rpg.rpgStat.api.RpgDamageEvent;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/** 고유 효과를 발동한다. 효과가 주는 피해는 다른 효과를 다시 발동하지 않는다. */
public final class EffectEngine implements Listener {

    private static final int TICKS_PER_SECOND = 20;

    private final JavaPlugin plugin;
    private final RpgStatApi stats;
    private final EquipmentTracker tracker;
    private final ItemFactory items;
    private final Supplier<Content> content;
    /** 유저마다 효과 이름과 다시 쓸 수 있는 시각. */
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    /** 유저마다 표시 이름과 사라지는 시각. */
    private final Map<UUID, Map<String, Long>> marks = new HashMap<>();

    public EffectEngine(JavaPlugin plugin, RpgStatApi stats, EquipmentTracker tracker, ItemFactory items, Supplier<Content> content) {
        this.plugin = plugin;
        this.stats = stats;
        this.tracker = tracker;
        this.items = items;
        this.content = content;
    }

    // ---- 발동 상황 ----

    /** 활의 공격력으로 빠르게 때리는 편이 쏘는 것보다 강해지지 않게 한다. */
    @EventHandler(ignoreCancelled = true)
    public void onRpgDamage(RpgDamageEvent event) {
        if (!event.isBasicAttack() || event.getProjectile() != null || !(event.getAttacker() instanceof Player player)) return;
        ItemDef.Equipment weapon = items.equipment(player.getInventory().getItemInMainHand());
        if (weapon != null && weapon.weaponType() != null && weapon.weaponType().ranged()) {
            event.setAttack(event.getAttack() * content.get().rangedMeleeMultiplier());
        }
    }

    @EventHandler
    public void onRpgDamageApplied(RpgDamageAppliedEvent event) {
        if (!event.isTriggerEffects()) return;
        if (event.getAttacker() instanceof Player player) {
            trigger(player, event.isBasicAttack() ? "hit" : "skill-hit", event.getVictim());
            if (event.isCritical()) trigger(player, "crit", event.getVictim());
        }
        if (event.getVictim() instanceof Player player) trigger(player, "hurt", event.getAttacker());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer != null && !(event.getEntity() instanceof Player)) trigger(killer, "kill", event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        marks.remove(event.getPlayer().getUniqueId());
        // 재접속으로 재사용 대기를 없앨 수 없게 cooldowns는 남겨 두고, 지난 것만 지운다
        long now = System.currentTimeMillis();
        cooldowns.values().forEach(map -> map.values().removeIf(until -> until <= now));
        cooldowns.values().removeIf(Map::isEmpty);
    }

    public void trigger(Player player, String trigger, LivingEntity target) {
        for (EffectDef effect : tracker.activeEffects(player)) {
            if (effect.trigger().equals(trigger) && ready(player, effect, target)) run(player, effect, target);
        }
    }

    private boolean ready(Player player, EffectDef effect, LivingEntity target) {
        if (effect.selfHealthBelow() < 100 && healthPercent(player) > effect.selfHealthBelow()) return false;
        if (effect.targetHealthBelow() < 100 && (target == null || healthPercent(target) > effect.targetHealthBelow())) return false;

        long now = System.currentTimeMillis();
        Map<String, Long> own = cooldowns.computeIfAbsent(player.getUniqueId(), key -> new HashMap<>());
        if (own.getOrDefault(effect.id(), 0L) > now) return false;
        if (ThreadLocalRandom.current().nextDouble(100) >= effect.chance()) return false;
        if (effect.cooldownSeconds() > 0) own.put(effect.id(), now + Math.round(effect.cooldownSeconds() * 1000));
        return true;
    }

    private static double healthPercent(LivingEntity entity) {
        return entity.getHealth() / entity.getAttribute(Attribute.MAX_HEALTH).getValue() * 100;
    }

    // ---- 하는 일 ----

    private void run(Player player, EffectDef effect, LivingEntity target) {
        Location at = (target != null ? target : player).getLocation().add(0, 1, 0);
        List<EffectDef.Damage> damages = new ArrayList<>();
        for (EffectDef.Action action : effect.actions()) {
            switch (action) {
                case EffectDef.Damage damage -> damages.add(damage);
                case EffectDef.Buff buff -> {
                    LivingEntity receiver = buff.onTarget() ? target : player;
                    if (receiver != null) {
                        stats.applyBuff(receiver, buff.buff(), buff.tier(), (int) Math.round(buff.seconds() * TICKS_PER_SECOND), player);
                    }
                }
                case EffectDef.Heal heal ->
                        stats.heal(player, player, stats.getStats(player).get(DetailStat.MAX_HEALTH) * heal.percent() / 100);
                case EffectDef.Mark mark -> marks.computeIfAbsent(player.getUniqueId(), key -> new HashMap<>())
                        .put(mark.mark(), System.currentTimeMillis() + Math.round(mark.seconds() * 1000));
                case EffectDef.PlaySound sound -> at.getWorld().playSound(at, sound.sound(), sound.volume(), sound.pitch());
                case EffectDef.ShowParticle particle -> at.getWorld().spawnParticle(particle.particle(), at, particle.count(), 0.5, 0.5, 0.5, 0.05);
            }
        }
        if (damages.isEmpty()) return;
        // 피해를 처리하는 도중에 같은 대상에게 또 피해를 주면 순서가 꼬이므로 다음 틱에 준다
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && !player.isDead()) damages.forEach(damage -> deal(player, damage, target, at));
        });
    }

    private void deal(Player player, EffectDef.Damage damage, LivingEntity target, Location at) {
        DamageRequest request = new DamageRequest(damage.kind(), damage.power() / 100, -1, false, false, false);
        for (LivingEntity victim : victims(player, damage, target, at)) stats.dealDamage(player, victim, request);
    }

    private static Collection<LivingEntity> victims(Player player, EffectDef.Damage damage, LivingEntity target, Location at) {
        if (damage.radius() <= 0) return target != null && target.isValid() && !target.isDead() ? List.of(target) : List.of();
        boolean aroundTarget = damage.aroundTarget() && target != null;
        Location center = aroundTarget ? at : player.getLocation();
        List<LivingEntity> victims = new ArrayList<>();
        for (var entity : center.getWorld().getNearbyEntities(center, damage.radius(), damage.radius(), damage.radius())) {
            if (entity instanceof LivingEntity living && isEnemy(living) && !(aroundTarget && living.equals(target))) victims.add(living);
        }
        return victims;
    }

    private static boolean isEnemy(LivingEntity entity) {
        return !(entity instanceof Player) && !(entity instanceof ArmorStand) && !(entity instanceof AbstractVillager)
                && !(entity instanceof Tameable pet && pet.isTamed()) && !entity.isDead() && !entity.isInvulnerable();
    }

    public boolean consumeMark(Player player, String mark) {
        Map<String, Long> own = marks.get(player.getUniqueId());
        Long until = own == null ? null : own.remove(mark);
        return until != null && until > System.currentTimeMillis();
    }
}
