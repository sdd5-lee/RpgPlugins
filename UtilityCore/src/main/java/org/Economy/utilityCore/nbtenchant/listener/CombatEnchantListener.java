package org.Economy.utilityCore.nbtenchant.listener;

import org.Economy.utilityCore.nbtenchant.manager.EnchantManager;
import org.Economy.utilityCore.nbtenchant.manager.EnchantValue;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.metadata.Metadatable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;
import org.rpg.rpgStat.api.RpgDamageEvent;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 전투 인챈트. 수치는 RpgStat 스탯으로 등록하고, 추가 피해는 RpgStat 공식으로 준다. */
public final class CombatEnchantListener implements Listener {

    private static final String SOURCE = "utilitycore:enchant";
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFF_HAND};
    private static final int EQUIPMENT_TICKS = 5;

    private static final String META_POWER = "adv_power_level";
    private static final String META_EXPLOSIVE = "explosive_level";
    private static final String META_SNIPER = "sniper";

    private final JavaPlugin plugin;
    private final EnchantManager manager;
    private final RpgStatApi stats;
    private final Map<UUID, ItemStack[]> lastSeen = new HashMap<>();
    private final Set<UUID> resonated = new HashSet<>();
    private int seenRevision;

    private CombatEnchantListener(JavaPlugin plugin, EnchantManager manager, RpgStatApi stats) {
        this.plugin = plugin;
        this.manager = manager;
        this.stats = stats;
    }

    /** 만든 뒤 스탯 API를 돌려준다. */
    public static RpgStatApi register(JavaPlugin plugin, EnchantManager manager) {
        RpgStatApi stats = Bukkit.getServicesManager().load(RpgStatApi.class);
        if (stats == null) throw new IllegalStateException("RpgStat이 켜져 있지만 API를 찾지 못했습니다.");
        CombatEnchantListener listener = new CombatEnchantListener(plugin, manager, stats);
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(listener::refresh),
                EQUIPMENT_TICKS, EQUIPMENT_TICKS);
        return stats;
    }

    // ==========================================
    // 장비 인챈트를 스탯으로
    // ==========================================

    /** 장비가 바뀌었을 때만 다시 계산한다. */
    private void refresh(Player player) {
        if (Bukkit.getPlayer(player.getUniqueId()) == null) return; // NPC
        if (seenRevision != manager.getRevision()) {
            seenRevision = manager.getRevision();
            lastSeen.clear(); // 인챈트 수치가 바뀌었으니 모두 다시 계산한다
        }
        ItemStack[] current = equipment(player);
        if (Arrays.equals(current, lastSeen.get(player.getUniqueId()))) return;

        for (ItemStack item : current) manager.refreshIfLegacy(item);
        ItemStack[] copy = equipment(player);
        for (int i = 0; i < copy.length; i++) copy[i] = copy[i] == null ? null : copy[i].clone();
        lastSeen.put(player.getUniqueId(), copy);

        List<StatModifier> modifiers = new ArrayList<>();
        ItemStack weapon = copy[0];
        DetailStat attack = isMagicWeapon(weapon) ? DetailStat.MAGIC_ATTACK : DetailStat.ATTACK;
        add(modifiers, weapon, EnchantValue.DESTRUCTIVE_POWER, attack);
        add(modifiers, weapon, EnchantValue.ADV_SHARPNESS, attack);
        add(modifiers, weapon, EnchantValue.FRENZY, DetailStat.ATTACK_SPEED);
        add(modifiers, weapon, EnchantValue.LIFESTEAL, DetailStat.LIFESTEAL);
        // 주로 쓰는 손에 드는 방패에도 방어구의 인챈트가 붙는다
        for (int i = isShield(weapon) ? 0 : 1; i < copy.length; i++) {
            add(modifiers, copy[i], EnchantValue.GIANT_VITALITY, DetailStat.MAX_HEALTH);
            add(modifiers, copy[i], EnchantValue.IRON_ARMOR, DetailStat.DEFENSE);
            add(modifiers, copy[i], EnchantValue.ADV_PROTECTION, DetailStat.DEFENSE);
            add(modifiers, copy[i], EnchantValue.ADV_PROTECTION, DetailStat.MAGIC_DEFENSE);
            add(modifiers, copy[i], EnchantValue.WIND_STEP, DetailStat.MOVE_SPEED);
        }
        stats.setSource(player, SOURCE, modifiers);
    }

    private static ItemStack[] equipment(Player player) {
        ItemStack[] items = new ItemStack[SLOTS.length];
        for (int i = 0; i < SLOTS.length; i++) items[i] = player.getInventory().getItem(SLOTS[i]);
        // 보조 손은 방패만 센다. 갑옷을 손에 들어 인챈트를 하나 더 받는 일을 막는다
        int last = items.length - 1;
        if (!isShield(items[last]) || isShield(items[0]) || isWeapon(items[last])) items[last] = null;
        return items;
    }

    private static boolean isShield(ItemStack item) {
        return item != null && (item.getType() == Material.SHIELD || "shield".equals(EnchantManager.rpgWeaponType(item)));
    }

    /** 공격 속도가 붙은 방패는 주로 쓰는 손에 드는 무기라서 보조 손에서는 세지 않는다. */
    private static boolean isWeapon(ItemStack shield) {
        return shield.hasItemMeta() && shield.getItemMeta().hasAttributeModifiers()
                && shield.getItemMeta().getAttributeModifiers(Attribute.ATTACK_SPEED) != null;
    }

    /** 지팡이처럼 기본 공격이 마법 피해인 RPG 무기인지. */
    private static boolean isMagicWeapon(ItemStack item) {
        return item != null && item.hasItemMeta() && DamageKind.MAGIC.id().equals(
                item.getItemMeta().getPersistentDataContainer().get(RpgStatApi.DAMAGE_KIND_KEY, PersistentDataType.STRING));
    }

    private void add(List<StatModifier> modifiers, ItemStack item, EnchantValue perLevel, DetailStat stat) {
        int level = manager.getEnchantLevel(item, perLevel.enchant());
        if (level > 0) modifiers.add(StatModifier.percent(stat, level * manager.getValue(perLevel)));
    }

    // 무기를 바꾸자마자 때려도 맞는 수치가 쓰이도록, RpgStat이 계산하기 전에 확인한다
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBeforeDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player victim) refresh(victim);
        if (event instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() instanceof Player attacker) refresh(attacker);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastSeen.remove(event.getPlayer().getUniqueId());
    }

    // ==========================================
    // 근접 공격
    // ==========================================

    @EventHandler(ignoreCancelled = true)
    public void onRpgDamage(RpgDamageEvent event) {
        if (event.getProjectile() instanceof Arrow arrow) {
            event.setAttack(event.getAttack() * powerMultiplier(arrow));
            if (arrow.hasMetadata(META_SNIPER)) event.setCritical(true);
        } else if (isMelee(event.getAttacker(), event.getProjectile() != null, event.isBasicAttack())
                && weaponLevel(event.getAttacker(), "처형") > 0 && isExecutable(event.getVictim())) {
            event.setMultiplier(event.getMultiplier() * (1 + percent(EnchantValue.EXECUTE_DAMAGE)));
        }
    }

    /** 피해가 확정된 뒤라서 취소된 공격에는 발동하지 않는다. 이때 대상의 체력은 아직 깎이기 전이다. */
    @EventHandler
    public void onRpgDamageApplied(RpgDamageAppliedEvent event) {
        if (!isMelee(event.getAttacker(), event.getProjectile() != null, event.isBasicAttack())) return;
        Player attacker = (Player) event.getAttacker();
        LivingEntity target = event.getVictim();
        Location center = target.getLocation().add(0, 1, 0);

        int weakness = weaponLevel(attacker, "쇠약");
        int frost = weaponLevel(attacker, "서리일격");
        if (weakness > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, weakness - 1));
        if (frost > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, frost - 1));

        if (weaponLevel(attacker, "흡혈") > 0) {
            attacker.playSound(attacker.getLocation(), Sound.ENTITY_WITCH_DRINK, 0.5f, 2.0f);
        }
        if (weaponLevel(attacker, "처형") > 0 && isExecutable(target)) {
            target.getWorld().spawnParticle(Particle.SOUL, center, 30, 0.5, 0.5, 0.5, 0.1);
            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_WITHER_BREAK_BLOCK, 1.0f, 1.5f);
        }

        int resonance = weaponLevel(attacker, "공명");
        UUID uuid = attacker.getUniqueId();
        // 휩쓸기로 여럿을 때려도 한 번만 발동한다
        if (resonance > 0 && resonated.add(uuid)) {
            Bukkit.getScheduler().runTask(plugin, () -> resonated.remove(uuid));
            splash(attacker, target, target.getLocation(), manager.getValue(EnchantValue.RESONANCE_RADIUS), event.getKind(), event.getAttack(),
                    percent(EnchantValue.RESONANCE_BASE) + percent(EnchantValue.RESONANCE) * resonance);
            target.getWorld().spawnParticle(Particle.SOUL, center, 1);
        }
    }

    /** 스킬에는 무기 인챈트가 발동하지 않는다. */
    private static boolean isMelee(LivingEntity attacker, boolean projectile, boolean basicAttack) {
        return attacker instanceof Player && !projectile && basicAttack;
    }

    private int weaponLevel(LivingEntity attacker, String enchant) {
        return manager.getEnchantLevel(((Player) attacker).getInventory().getItemInMainHand(), enchant);
    }

    private boolean isExecutable(LivingEntity target) {
        return target.getHealth() <= target.getAttribute(Attribute.MAX_HEALTH).getValue() * percent(EnchantValue.EXECUTE_HEALTH);
    }

    private double percent(EnchantValue value) {
        return manager.getValue(value) / 100;
    }

    /** 때린 대상을 뺀 주변에 피해를 준다. 이 피해로는 다른 인챈트가 발동하지 않는다. */
    private void splash(Player attacker, Entity direct, Location center, double radius, DamageKind kind, double attack, double coefficient) {
        DamageRequest request = DamageRequest.splash(kind, attack, coefficient);
        for (Entity nearby : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (nearby instanceof LivingEntity living && !nearby.equals(attacker) && !nearby.equals(direct)) {
                stats.dealDamage(attacker, living, request);
            }
        }
    }

    // ==========================================
    // 활
    // ==========================================

    @EventHandler(ignoreCancelled = true)
    public void onBowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getProjectile() instanceof Arrow arrow)) return;
        mark(arrow, META_POWER, manager.getEnchantLevel(event.getBow(), "상위힘"));
        mark(arrow, META_EXPLOSIVE, manager.getEnchantLevel(event.getBow(), "폭발화살"));
        mark(arrow, META_SNIPER, manager.getEnchantLevel(event.getBow(), "저격수"));
    }

    private void mark(Arrow arrow, String key, int level) {
        if (level > 0) arrow.setMetadata(key, new FixedMetadataValue(plugin, level));
    }

    private static int markedLevel(Metadatable arrow, String key) {
        return arrow.hasMetadata(key) ? arrow.getMetadata(key).get(0).asInt() : 0;
    }

    private double powerMultiplier(Arrow arrow) {
        return 1 + percent(EnchantValue.ADV_POWER) * markedLevel(arrow, META_POWER);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) return;
        int level = markedLevel(arrow, META_EXPLOSIVE);
        if (level <= 0) return;
        arrow.removeMetadata(META_EXPLOSIVE, plugin); // 관통 화살도 한 번만 폭발한다
        // 지금 없애면 직접 맞은 대상의 피해를 계산할 때 쏜 순간의 스탯을 찾지 못한다
        Bukkit.getScheduler().runTask(plugin, arrow::remove);

        Location center = arrow.getLocation();
        center.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
        center.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);
        if (!(arrow.getShooter() instanceof Player shooter) || !shooter.isOnline()) return;
        double attack = stats.getShotAttack(arrow) * powerMultiplier(arrow);
        if (attack > 0) splash(shooter, event.getHitEntity(), center, manager.getValue(EnchantValue.EXPLOSIVE_ARROW_RADIUS), DamageKind.PHYSICAL, attack,
                percent(EnchantValue.EXPLOSIVE_ARROW_BASE) + percent(EnchantValue.EXPLOSIVE_ARROW) * level);
    }
}
