package org.rpg.rpgItem.item;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Container;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Mob;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.BrewingStandFuelEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.content.ItemDef;

import java.util.List;
import java.util.Set;

/** RPG 아이템이 바닐라 기능으로 사라지거나 바뀌지 않게 막는다. */
public final class VanillaGuard implements Listener {

    /** 결과를 미리 막는 이벤트가 없어서, 결과를 꺼내는 클릭을 막는 창. */
    private static final Set<InventoryType> RESULT_CLICK =
            Set.of(InventoryType.MERCHANT, InventoryType.STONECUTTER, InventoryType.LOOM, InventoryType.CARTOGRAPHY);
    /** 우클릭하면 손에 든 아이템을 가져가는 블록. 아이템 사용만 막아서는 막히지 않는다. */
    private static final Set<Material> TAKING_BLOCKS = Set.of(Material.COMPOSTER, Material.JUKEBOX, Material.RESPAWN_ANCHOR,
            Material.FLOWER_POT, Material.CHISELED_BOOKSHELF, Material.DECORATED_POT, Material.VAULT, Material.TNT, Material.CAKE,
            Material.BEEHIVE, Material.BEE_NEST);
    private static final List<Tag<Material>> TAKING_TAGS =
            List.of(Tag.CAMPFIRES, Tag.CAULDRONS, Tag.ALL_SIGNS, Tag.CANDLES, Tag.CANDLE_CAKES, Tag.WOODEN_SHELVES);

    private final ItemFactory items;

    public VanillaGuard(ItemFactory items) {
        this.items = items;
    }

    private boolean isRpg(ItemStack item) {
        return items.id(item) != null;
    }

    private boolean anyRpg(ItemStack[] contents) {
        for (ItemStack item : contents) {
            if (isRpg(item)) return true;
        }
        return false;
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        if (anyRpg(event.getInventory().getMatrix())) event.getInventory().setResult(null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState() instanceof Container crafter && anyRpg(crafter.getInventory().getContents())) event.setCancelled(true);
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent event) {
        if (anyRpg(event.getInventory().getContents())) event.setResult(null);
    }

    @EventHandler
    public void onSmithing(PrepareSmithingEvent event) {
        if (anyRpg(event.getInventory().getContents())) event.setResult(null);
    }

    @EventHandler
    public void onGrindstone(PrepareGrindstoneEvent event) {
        if (anyRpg(event.getInventory().getContents())) event.setResult(null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEnchant(PrepareItemEnchantEvent event) {
        if (isRpg(event.getItem())) event.setCancelled(true);
    }

    /** RPG 재료를 청금석 대신 쓰는 것을 막는다. */
    @EventHandler(ignoreCancelled = true)
    public void onEnchantPay(EnchantItemEvent event) {
        if (anyRpg(event.getInventory().getContents())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTakeResult(InventoryClickEvent event) {
        if (event.getSlotType() != InventoryType.SlotType.RESULT || !RESULT_CLICK.contains(event.getInventory().getType())) return;
        ItemStack[] contents = event.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            // 결과 칸에는 플러그인이 파는 RPG 아이템이 있을 수 있다
            if (slot != event.getRawSlot() && isRpg(contents[slot])) event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSmelt(FurnaceSmeltEvent event) {
        if (isRpg(event.getSource())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(FurnaceBurnEvent event) {
        if (isRpg(event.getFuel())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        if (isRpg(event.getContents().getIngredient())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBrewingFuel(BrewingStandFuelEvent event) {
        if (isRpg(event.getFuel())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isRpg(event.getItemInHand())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (isRpg(event.getItem())) event.setCancelled(true);
    }

    /** 뼛가루나 염료처럼 쓰면 사라지는 재료를 막는다. 블록이나 문을 여는 것은 그대로 된다. */
    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled를 쓰지 않는다
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (isIngredient(event.getItem())) event.setUseItemInHand(Event.Result.DENY);
        if (event.getClickedBlock() != null && takesItem(event.getClickedBlock().getType()) && isRpg(event.getItem())) {
            event.setUseInteractedBlock(Event.Result.DENY);
        }
    }

    private static boolean takesItem(Material block) {
        return TAKING_BLOCKS.contains(block) || TAKING_TAGS.stream().anyMatch(tag -> tag.isTagged(block));
    }

    /** 동물에게 먹이거나 골렘을 고치는 데 쓰지 못하게 한다. 주민은 재료를 들고도 말을 걸 수 있다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onUseOnEntity(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof Mob mob && !(mob instanceof AbstractVillager)
                && isIngredient(event.getPlayer().getInventory().getItem(event.getHand()))) event.setCancelled(true);
    }

    private boolean isIngredient(ItemStack item) {
        return isRpg(item) && !(items.def(item) instanceof ItemDef.Equipment);
    }
}
