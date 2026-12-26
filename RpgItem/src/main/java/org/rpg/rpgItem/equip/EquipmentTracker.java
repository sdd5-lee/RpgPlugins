package org.rpg.rpgItem.equip;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.ItemFrames;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.EquipSlot;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.item.ItemFactory;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** 착용한 장비의 스탯을 부위마다 RpgStat에 등록하고, 작동하는 고유 효과를 기억한다. */
public final class EquipmentTracker implements Listener {

    private static final class Worn {
        final EnumMap<EquipSlot, ItemStack> seen = new EnumMap<>(EquipSlot.class);
        final EnumMap<EquipSlot, List<EffectDef>> effects = new EnumMap<>(EquipSlot.class);
        /** 아이템은 그대로인데 설정이 바뀌어서 다시 계산할 부위. */
        final Set<EquipSlot> stale = EnumSet.noneOf(EquipSlot.class);
        int level = -1;
        /** 가진 장비의 설명을 맞췄을 때의 테두리 설정. */
        boolean frames;
    }

    private final RpgStatApi stats;
    private final ItemFactory items;
    private final Map<UUID, Worn> players = new HashMap<>();

    public EquipmentTracker(RpgStatApi stats, ItemFactory items) {
        this.stats = stats;
        this.items = items;
    }

    public void refreshAll() {
        Bukkit.getOnlinePlayers().forEach(this::refresh);
    }

    /** 설정을 다시 읽었을 때 모두 처음부터 계산하게 한다. */
    public void forgetAll() {
        players.clear();
    }

    /** 장비 하나의 설정이 바뀌었을 때, 그 장비를 쓰는 부위만 다시 계산하게 한다. */
    public void refreshEquipment(String id) {
        players.values().forEach(worn -> worn.seen.forEach((slot, item) -> {
            if (id.equals(items.id(item))) worn.stale.add(slot);
        }));
    }

    /** 플러그인이 꺼질 때 장비 스탯을 뺀다. */
    public void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            for (EquipSlot slot : EquipSlot.values()) stats.removeSource(player, slot.source());
        }
        players.clear();
    }

    /** 바뀐 부위만 다시 등록한다. */
    public void refresh(Player player) {
        if (Bukkit.getPlayer(player.getUniqueId()) == null) return; // NPC
        Worn worn = players.computeIfAbsent(player.getUniqueId(), key -> new Worn());
        int level = stats.getLevel(player);
        boolean levelChanged = worn.level != level;
        boolean first = worn.level < 0;
        worn.level = level;
        if (first || worn.frames != ItemFrames.isEnabled()) {
            worn.frames = ItemFrames.isEnabled();
            refreshCarried(player);
        }

        for (EquipSlot slot : EquipSlot.values()) {
            ItemStack item = player.getInventory().getItem(slot.bukkit());
            if (item != null && item.getType().isAir()) item = null;
            boolean itemChanged = !Objects.equals(item, worn.seen.get(slot));
            if (!worn.stale.remove(slot) && !first && !levelChanged && !itemChanged) continue;

            if (item != null && items.refresh(item)) player.getInventory().setItem(slot.bukkit(), item);
            worn.seen.put(slot, item == null ? null : item.clone());
            apply(player, worn, slot, item, itemChanged);
        }
    }

    /** 들고만 있는 장비의 설명도 지금 설정에 맞춘다. 상자에 든 것은 꺼내서 다시 접속하면 맞춰진다. */
    private void refreshCarried(Player player) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (contents[slot] != null && items.refresh(contents[slot])) player.getInventory().setItem(slot, contents[slot]);
        }
    }

    private void apply(Player player, Worn worn, EquipSlot slot, ItemStack item, boolean notify) {
        worn.effects.remove(slot);
        ItemDef.Equipment def = items.equipment(item);
        if (def == null || def.slot() != slot) {
            stats.removeSource(player, slot.source());
            return;
        }
        if (def.requiredLevel() > worn.level) {
            stats.removeSource(player, slot.source());
            if (notify) player.sendMessage("§c[장비] 레벨 " + def.requiredLevel() + "부터 쓸 수 있습니다. 지금은 스탯이 적용되지 않습니다.");
            return;
        }
        stats.setSource(player, slot.source(), items.modifiers(item, def));
        worn.effects.put(slot, def.effects());
    }

    /** 한 부위의 장비에서 작동하는 능력. */
    public List<EffectDef> effects(Player player, EquipSlot slot) {
        Worn worn = players.get(player.getUniqueId());
        return worn == null ? List.of() : worn.effects.getOrDefault(slot, List.of());
    }

    /** 이 아이템을 주로 쓰는 손에 들었을 때 작동하는 능력. 손에서 막 빠져나간 아이템을 확인할 때 쓴다. */
    public List<EffectDef> effectsInHand(Player player, ItemStack item) {
        ItemDef.Equipment def = items.equipment(item);
        boolean usable = def != null && def.slot() == EquipSlot.MAINHAND && def.requiredLevel() <= stats.getLevel(player);
        return usable ? def.effects() : List.of();
    }

    /** 같은 효과가 여러 부위에 있어도 하나로 본다. */
    public Collection<EffectDef> activeEffects(Player player) {
        Worn worn = players.get(player.getUniqueId());
        if (worn == null) return List.of();
        Map<String, EffectDef> unique = new LinkedHashMap<>();
        worn.effects.values().forEach(effects -> effects.forEach(effect -> unique.putIfAbsent(effect.id(), effect)));
        return List.copyOf(unique.values());
    }

    // 무기를 바꾸자마자 때리거나 쏴도 맞는 수치가 쓰이도록, RpgStat이 계산하기 전에 확인한다

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBeforeDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player victim) refresh(victim);
        if (event instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() instanceof Player attacker) refresh(attacker);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBeforeShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player) refresh(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        players.remove(event.getPlayer().getUniqueId());
    }
}
