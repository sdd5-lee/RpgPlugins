package org.rpg.rpgItem.equip;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.EquipSlot;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.Trigger;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;
import org.rpg.rpgStat.api.RpgDamageEvent;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/** 장비의 능력을 발동한다. 능력이 주는 피해는 다른 능력을 다시 발동하지 않는다. */
public final class EffectEngine implements Listener {

    private static final int TICKS_PER_SECOND = 20;

    private final JavaPlugin plugin;
    private final RpgStatApi stats;
    private final EquipmentTracker tracker;
    private final ItemFactory items;
    private final Supplier<Content> content;
    private final CommandRunner commands;
    /** 유저마다 효과 이름과 다시 쓸 수 있는 시각. */
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    /** 유저마다 표시 이름과 사라지는 시각. */
    private final Map<UUID, Map<String, Long>> marks = new HashMap<>();
    /** 방금 창에서 아이템을 옮기거나 창을 닫은 유저. */
    private final Set<UUID> usingWindow = new HashSet<>();
    /** 방금 버리기 키로 능력을 쓴 유저. */
    private final Set<UUID> justDropped = new HashSet<>();

    public EffectEngine(JavaPlugin plugin, RpgStatApi stats, EquipmentTracker tracker, ItemFactory items, Supplier<Content> content) {
        this.plugin = plugin;
        this.stats = stats;
        this.tracker = tracker;
        this.items = items;
        this.content = content;
        this.commands = new CommandRunner(plugin.getLogger());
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
            trigger(player, event.isBasicAttack() ? Trigger.HIT : Trigger.SKILL_HIT, event.getVictim());
            if (event.isCritical()) trigger(player, Trigger.CRIT, event.getVictim());
            // 적을 때린 좌클릭에는 클릭 이벤트가 오지 않는다
            if (event.isBasicAttack() && event.getProjectile() == null) {
                List<EffectDef> effects = tracker.effects(player, EquipSlot.MAINHAND);
                press(player, effects, sneaking(player, effects, Trigger.LEFT_CLICK, Trigger.SNEAK_LEFT_CLICK), event.getVictim());
            }
        }
        if (event.getVictim() instanceof Player player) trigger(player, Trigger.HURT, event.getAttacker());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer != null && !(event.getEntity() instanceof Player)) trigger(killer, Trigger.KILL, event.getEntity());
    }

    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled를 쓰지 않고, 아이템 사용이 막혔는지를 본다
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL || event.useItemInHand() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        boolean left = event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK;
        // 버리기 키를 누르면 팔을 휘두르는 동작이 좌클릭으로 들어올 수 있다
        if (left && justDropped.contains(player.getUniqueId())) return;
        // 문이나 상자를 여는 우클릭에는 발동하지 않는다. 웅크리면 블록을 열지 않으므로 발동한다
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock().getType().isInteractable() && !player.isSneaking()) return;
        tracker.refresh(player); // 무기를 바꾸자마자 눌러도 지금 든 장비로 발동하게 한다
        EquipSlot slot = event.getHand() == EquipmentSlot.OFF_HAND ? EquipSlot.OFFHAND : EquipSlot.MAINHAND;
        List<EffectDef> effects = tracker.effects(player, slot);
        Trigger trigger = left ? sneaking(player, effects, Trigger.LEFT_CLICK, Trigger.SNEAK_LEFT_CLICK)
                : sneaking(player, effects, Trigger.RIGHT_CLICK, Trigger.SNEAK_RIGHT_CLICK);
        if (has(effects, trigger)) press(player, effects, trigger, lookingAt(player));
    }

    /** 버리기 키로 쓰는 능력이 있는 무기는 재사용 대기 중에도 버려지지 않는다. 버리려면 인벤토리 창에서 버린다. */
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        ItemStack dropped = event.getItemDrop().getItemStack();
        ItemStack left = player.getInventory().getItemInMainHand();
        boolean fromHand = left.getType().isAir() || left.isSimilar(dropped);
        if (!fromHand || usingWindow.contains(player.getUniqueId()) || !has(tracker.effectsInHand(player, dropped), Trigger.DROP)) return;
        event.setCancelled(true);
        remember(justDropped, player, 2);
        // 이벤트가 끝나야 무기가 손으로 돌아온다
        Bukkit.getScheduler().runTask(plugin, () -> {
            // 기절했을 때 클릭은 RpgStat이 막지만 버리기 키는 막지 않는다
            if (!player.isOnline() || player.isDead() || !stats.canAttack(player)) return;
            tracker.refresh(player);
            List<EffectDef> effects = tracker.effects(player, EquipSlot.MAINHAND);
            if (has(effects, Trigger.DROP)) press(player, effects, Trigger.DROP, lookingAt(player));
        });
    }

    // 창에서 버린 아이템도 같은 이벤트로 들어온다. 이벤트만으로는 버리기 키와 구별할 수 없어서 바로 앞의 창 조작을 기억한다.
    // 취소된 클릭은 아이템을 버리지 않는다

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWindowClick(InventoryClickEvent event) {
        remember(usingWindow, event.getWhoClicked(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWindowClose(InventoryCloseEvent event) {
        remember(usingWindow, event.getPlayer(), 1);
    }

    private void remember(Set<UUID> players, HumanEntity player, int ticks) {
        if (players.add(player.getUniqueId())) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> players.remove(player.getUniqueId()), ticks);
        }
    }

    /** 웅크리고 누르면 쉬프트 능력을 쓰고, 그런 능력이 없는 장비는 그냥 누른 것으로 본다. */
    private static Trigger sneaking(Player player, List<EffectDef> effects, Trigger normal, Trigger sneak) {
        return player.isSneaking() && has(effects, sneak) ? sneak : normal;
    }

    private static boolean has(List<EffectDef> effects, Trigger trigger) {
        return effects.stream().anyMatch(effect -> effect.trigger() == trigger);
    }

    /** 유저가 직접 누른 능력은 누른 손에 든 장비의 것만 발동한다. */
    private void press(Player player, List<EffectDef> effects, Trigger trigger, LivingEntity target) {
        for (EffectDef effect : effects) {
            if (effect.trigger() != trigger) continue;
            long left = cooldownLeft(player, effect);
            if (left > 0) {
                notice(player, trigger, effect.name() + ": " + (left + 999) / 1000 + "초 뒤에 쓸 수 있습니다.");
            } else if (target == null && effect.needsTarget()) {
                notice(player, trigger, effect.name() + ": 대상을 바라보고 쓰세요.");
            } else if (ready(player, effect, target)) {
                run(player, effect, target);
            }
        }
    }

    /** 좌클릭은 공격할 때마다 누르므로 알리지 않는다. */
    private static void notice(Player player, Trigger trigger, String text) {
        if (trigger != Trigger.LEFT_CLICK) player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacy("§c" + text));
    }

    /** 바라보는 곳에 있는 적이나 유저. 벽에 가리면 null. */
    private LivingEntity lookingAt(Player player) {
        Location eye = player.getEyeLocation();
        RayTraceResult hit = player.getWorld().rayTrace(eye, eye.getDirection(), content.get().clickRange(), FluidCollisionMode.NEVER, true, 0.3,
                entity -> entity instanceof LivingEntity living && !living.equals(player)
                        && (living instanceof Player other ? player.canSee(other) && other.getGameMode() != GameMode.SPECTATOR : isEnemy(living)));
        return hit == null ? null : (LivingEntity) hit.getHitEntity();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        marks.remove(event.getPlayer().getUniqueId());
        // 재접속으로 재사용 대기를 없앨 수 없게 cooldowns는 남겨 두고, 지난 것만 지운다
        long now = System.currentTimeMillis();
        cooldowns.values().forEach(map -> map.values().removeIf(until -> until <= now));
        cooldowns.values().removeIf(Map::isEmpty);
    }

    public void trigger(Player player, Trigger trigger, LivingEntity target) {
        for (EffectDef effect : tracker.activeEffects(player)) {
            if (effect.trigger() == trigger && ready(player, effect, target)) run(player, effect, target);
        }
    }

    private boolean ready(Player player, EffectDef effect, LivingEntity target) {
        if (effect.selfHealthBelow() < 100 && healthPercent(player) > effect.selfHealthBelow()) return false;
        if (effect.targetHealthBelow() < 100 && (target == null || healthPercent(target) > effect.targetHealthBelow())) return false;

        if (cooldownLeft(player, effect) > 0 || ThreadLocalRandom.current().nextDouble(100) >= effect.chance()) return false;
        if (effect.cooldownSeconds() > 0) {
            cooldowns.computeIfAbsent(player.getUniqueId(), key -> new HashMap<>())
                    .put(effect.id(), System.currentTimeMillis() + Math.round(effect.cooldownSeconds() * 1000));
        }
        return true;
    }

    /** 다시 쓸 수 있을 때까지 남은 밀리초. 바로 쓸 수 있으면 0 이하. */
    private long cooldownLeft(Player player, EffectDef effect) {
        return cooldowns.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(effect.id(), 0L) - System.currentTimeMillis();
    }

    private static double healthPercent(LivingEntity entity) {
        return entity.getHealth() / entity.getAttribute(Attribute.MAX_HEALTH).getValue() * 100;
    }

    // ---- 하는 일 ----

    private void run(Player player, EffectDef effect, LivingEntity target) {
        Location at = (target != null ? target : player).getLocation().add(0, 1, 0);
        List<Runnable> later = new ArrayList<>();
        for (EffectDef.Action action : effect.actions()) {
            switch (action) {
                case EffectDef.Damage damage -> later.add(() -> deal(player, damage, target, at));
                case EffectDef.Push push -> later.add(() -> push(player, target, push.power()));
                case EffectDef.RunCommand command -> later.add(() -> commands.run(player, command, target, content.get().logCommands()));
                case EffectDef.Lightning ignored -> at.getWorld().strikeLightningEffect(at);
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
        if (later.isEmpty()) return;
        // 피해를 처리하는 도중에 같은 대상에게 또 피해를 주면 순서가 꼬이고, 밀어내는 힘은 맞을 때의 넉백에 덮인다.
        // 명령어도 이벤트 안에서 창을 열거나 이동시킬 수 있으므로 모두 다음 틱에 한다
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && !player.isDead()) later.forEach(Runnable::run);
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

    /** 넉백 저항이 있는 몬스터는 그만큼 덜 밀린다. */
    private static void push(Player player, LivingEntity target, double power) {
        if (target == null || target instanceof Player || !target.isValid()) return;
        AttributeInstance resistance = target.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        double rate = 1 - Math.clamp(resistance == null ? 0 : resistance.getValue(), 0, 1);
        Vector away = target.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
        if (away.lengthSquared() < 0.01) away = player.getLocation().getDirection().setY(0);
        if (away.lengthSquared() < 0.01) return;
        target.setVelocity(away.normalize().multiply(power).setY(0.3).multiply(rate));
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
