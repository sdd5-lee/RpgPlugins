package org.rpg.rpgSkill.hotbar;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.ActionBar;
import org.rpg.rpgSkill.player.DamageEstimate;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.ArrayList;
import java.util.List;

/** 핫바 3~8번에 스킬 아이콘을 고정해 재사용 대기를 보여 주고, 번호 키로도 시전한다. 1번은 무기, 2번과 9번은 소모품 자리다. */
public final class HotbarListener implements Listener {

    private final Plugin plugin;
    private final SkillService service;
    private final SkillIcons icons;

    public HotbarListener(Plugin plugin, SkillService service) {
        this.plugin = plugin;
        this.service = service;
        this.icons = new SkillIcons(plugin);
    }

    private static boolean isSkillSlot(int slot) {
        return slot >= SkillService.FIRST_HOTBAR_SLOT && slot < SkillService.FIRST_HOTBAR_SLOT + SkillService.SLOTS;
    }

    /** 크리에이티브와 관전 모드에서는 핫바를 그대로 쓴다. */
    private static boolean locks(GameMode mode) {
        return mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE;
    }

    boolean isLocked(Player player) {
        return service.isLoaded(player) && locks(player.getGameMode());
    }

    // ==========================================
    // 아이콘
    // ==========================================

    /** 아이콘을 지금 장착한 스킬에 맞춘다. 그 자리에 있던 아이템은 안전하게 옮긴다. */
    public void update(Player player) {
        if (!isLocked(player) || player.isDead()) return;
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> displaced = new ArrayList<>();
        boolean blocking = service.blocksWithWeapon(player);
        for (int i = 0; i < SkillService.SLOTS; i++) {
            SkillDefinition skill = service.equipped(player, i);
            int level = skill == null ? 0 : service.getSkillLevel(player, skill.id());
            ItemStack current = inventory.getItem(SkillService.FIRST_HOTBAR_SLOT + i);
            DamageEstimate damage = skill == null ? null : service.damageOf(player, skill, level);
            String signature = icons.signature(current);
            String key = SkillKey.of(i).displayName(blocking);
            if (!SkillIcons.signatureOf(i, key, skill, level, damage).equals(signature)) {
                if (signature == null && current != null && !current.getType().isAir()) displaced.add(current.clone());
                inventory.setItem(SkillService.FIRST_HOTBAR_SLOT + i, icons.create(i, key, skill, level, damage));
            }
            int wanted = skill == null ? 0 : (int) Math.ceil(service.getCooldown(player, skill.id()) * 20);
            ItemStack icon = inventory.getItem(SkillService.FIRST_HOTBAR_SLOT + i);
            // 서버의 틱이 조금 밀리는 정도의 차이로 표시를 다시 시작하지 않는다
            if (Math.abs(player.getCooldown(icon) - wanted) > 10 || wanted == 0 && player.getCooldown(icon) > 0) player.setCooldown(icon, wanted);
        }
        if (isSkillSlot(inventory.getHeldItemSlot())) inventory.setHeldItemSlot(SkillService.WEAPON_SLOT);
        if (!displaced.isEmpty()) {
            service.core().giveItems(player, displaced, "스킬 칸에 있던 아이템");
            player.sendMessage("§e[스킬] §f핫바 3~8번은 스킬의 재사용 대기를 보여 주는 칸이라서 있던 아이템을 옮겼습니다.");
        }
    }

    /** 서버가 갑자기 꺼져 아이템으로 남은 아이콘까지 모두 지운다. */
    public void removeIcons(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (icons.isIcon(inventory.getItem(slot))) inventory.setItem(slot, null);
        }
        if (icons.isIcon(player.getItemOnCursor())) player.setItemOnCursor(null);
    }

    // ==========================================
    // 시전
    // ==========================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (!isSkillSlot(event.getNewSlot()) || !isLocked(player)) return;
        event.setCancelled(true);
        // 취소하면 서버가 지금 손의 위치를 다시 보내므로, 물약 칸에서 눌러도 무기로 돌아온다
        player.getInventory().setHeldItemSlot(SkillService.WEAPON_SLOT);
        int slot = event.getNewSlot() - SkillService.FIRST_HOTBAR_SLOT;
        // 방패를 들면 우클릭이 막기라서, 그 칸은 번호 키를 꺼도 쓸 수 있어야 한다
        if (!service.settings().numberKeys && !(slot == SkillKey.RIGHT.ordinal() && service.blocksWithWeapon(player))) return;
        String problem = service.pressSlot(player, slot);
        if (problem != null) ActionBar.send(player, "§c" + problem);
    }

    // ==========================================
    // 아이콘 지키기
    // ==========================================

    // 다른 플러그인의 창이 아이콘을 팔거나 넣지 못하게 가장 먼저 막는다
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !isLocked(player)) return;
        boolean onSlot = event.getClickedInventory() instanceof PlayerInventory && isSkillSlot(event.getSlot());
        boolean byNumber = event.getClick() == ClickType.NUMBER_KEY && isSkillSlot(event.getHotbarButton());
        if (onSlot || byNumber || icons.isIcon(event.getCurrentItem()) || icons.isIcon(event.getCursor())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !isLocked(player)) return;
        for (int raw : event.getRawSlots()) {
            Inventory inventory = event.getView().getInventory(raw);
            if (inventory instanceof PlayerInventory && isSkillSlot(event.getView().convertSlot(raw))) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (icons.isIcon(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (icons.isIcon(event.getMainHandItem()) || icons.isIcon(event.getOffHandItem())) event.setCancelled(true);
    }

    /** 아이콘을 손에 든 틈에 쓰거나 설치하지 못하게 한다. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.PHYSICAL && icons.isIcon(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(icons::isIcon);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        updateLater(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        if (!locks(event.getNewGameMode())) removeIcons(event.getPlayer());
        else updateLater(event.getPlayer());
    }

    private void updateLater(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) update(player);
        });
    }
}
