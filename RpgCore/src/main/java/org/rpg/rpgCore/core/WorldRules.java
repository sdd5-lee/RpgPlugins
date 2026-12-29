package org.rpg.rpgCore.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;

/** 모든 월드에 똑같이 적용하는 규칙. 죽어도 아이템을 지키고, 맵의 블록을 바꾸지 못하게 하고, 배고픔을 없앤다. 기본 월드의 시간도 정한다. */
public final class WorldRules implements Listener {

    public static final String BUILD_PERMISSION = "rpgcore.build";

    /** 낮과 밤이 흐르게 두는 값. */
    public static final int FLOWING = -1;
    public static final int NOON = 6000;

    private static final int FULL = 20;

    /** 설정을 읽기 전에도 지킨다. */
    private boolean keepInventory = true;
    private boolean protectBlocks = true;
    private boolean noHunger = true;
    private int mainTime = FLOWING;

    /** @param mainTime 기본 월드에 멈춰 둘 시간. {@link #FLOWING}이면 흐른다 */
    public void set(boolean keepInventory, boolean protectBlocks, boolean noHunger, int mainTime) {
        this.keepInventory = keepInventory;
        this.protectBlocks = protectBlocks;
        this.noHunger = noHunger;
        this.mainTime = mainTime;
        setAdvancing(mainWorld(), mainTime == FLOWING);
        holdTime();
        if (noHunger) Bukkit.getOnlinePlayers().forEach(player -> player.setFoodLevel(FULL));
    }

    // ==========================================
    // 인벤토리 세이브
    // ==========================================

    /** 다른 플러그인이 아이템이 떨어지는지 보고 움직이도록 가장 먼저 정한다. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        if (!keepInventory) return;
        event.setKeepInventory(true);
        event.setKeepLevel(true);
        // 지우지 않으면 가지고 있으면서 떨어지기도 해서 복제된다
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    // ==========================================
    // 배고픔
    // ==========================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (noHunger) event.setFoodLevel(FULL);
    }

    /** 배고픔이 가득하면 저절로 차는 체력. 스킬, 물약, 체력 재생 스탯의 회복은 그대로다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFullHeal(EntityRegainHealthEvent event) {
        if (noHunger && event.getEntity() instanceof Player && event.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED) event.setCancelled(true);
    }

    /** 배고픔을 없애기 전에 배고픈 채로 나간 유저. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (noHunger) event.getPlayer().setFoodLevel(FULL);
    }

    // ==========================================
    // 시간
    // ==========================================

    private static World mainWorld() {
        return Bukkit.getWorlds().getFirst();
    }

    /** 게임 규칙은 월드에 저장되므로, 흐르게 바꾸면 다시 켜야 한다. 상수의 이름이 Spigot과 Paper에서 서로 달라 게임 안의 이름으로 찾는다. */
    @SuppressWarnings("unchecked")
    private static void setAdvancing(World world, boolean advancing) {
        GameRule<Boolean> rule = (GameRule<Boolean>) Registry.GAME_RULE.get(NamespacedKey.minecraft("advance_time"));
        if (rule != null) world.setGameRule(rule, advancing);
    }

    /** 명령어나 다른 플러그인이 시간을 바꿔도 되돌린다. 매초 부른다. */
    public void holdTime() {
        if (mainTime != FLOWING && mainWorld().getTime() != mainTime) mainWorld().setTime(mainTime);
    }

    // ==========================================
    // 블록 보호
    // ==========================================

    /** @param who 바꾸려는 것. 유저가 아니거나 없으면 언제나 막는다 */
    private void protect(Cancellable event, Entity who) {
        if (isProtected(who)) event.setCancelled(true);
    }

    private boolean isProtected(Entity who) {
        boolean builder = who instanceof Player player && player.getGameMode() == GameMode.CREATIVE && player.hasPermission(BUILD_PERMISSION);
        return protectBlocks && !builder;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        protect(event, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        protect(event, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        protect(event, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        protect(event, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHarvest(PlayerHarvestBlockEvent event) {
        protect(event, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent event) {
        protect(event, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        protect(event, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSign(SignChangeEvent event) {
        protect(event, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        protect(event, null);
    }

    /** 껍질 벗기기, 밭 갈기, 몬스터가 블록을 드는 것, 화살로 단지 깨기. 모래가 떨어지는 것은 그대로 둔다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof FallingBlock)) protect(event, event.getEntity());
    }

    /** 밭과 거북알을 밟아 망가뜨리는 것. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTrample(PlayerInteractEvent event) {
        if (event.getAction() != Action.PHYSICAL || event.getClickedBlock() == null) return;
        Material type = event.getClickedBlock().getType();
        if (type == Material.FARMLAND || type == Material.TURTLE_EGG) protect(event, event.getPlayer());
    }

    /**
     * 손에 든 것을 넣거나 모양을 바꾸는 우클릭. 항아리는 들고 있던 무기도 받는데, 부술 수 없으니 다시 꺼낼 수 없다.
     * 블록만 막아서 무기의 우클릭 능력은 그대로 나간다. 명령어 블록과 뽑기 상자가 먼저 보도록 나중에 막는다.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        if (changesOnUse(event.getClickedBlock().getType()) && isProtected(event.getPlayer())) event.setUseInteractedBlock(Event.Result.DENY);
    }

    private static boolean changesOnUse(Material type) {
        return switch (type) {
            case DECORATED_POT, CHISELED_BOOKSHELF, JUKEBOX, COMPOSTER, CAKE -> true;
            default -> Tag.WOODEN_SHELVES.isTagged(type) || Tag.FLOWER_POTS.isTagged(type) || Tag.CAMPFIRES.isTagged(type)
                    || Tag.CAULDRONS.isTagged(type) || Tag.CANDLES.isTagged(type) || Tag.CANDLE_CAKES.isTagged(type);
        };
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTakeBook(PlayerTakeLecternBookEvent event) {
        protect(event, event.getPlayer());
    }

    /** 폭발의 피해는 그대로 두고 블록만 지킨다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (protectBlocks) event.blockList().clear();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (protectBlocks) event.blockList().clear();
    }

    // ==========================================
    // 액자와 그림
    // ==========================================

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        protect(event, event.getPlayer());
    }

    /** 뒤의 블록이 없어져서 떨어지는 것은 그대로 둔다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (event instanceof HangingBreakByEntityEvent byEntity) protect(event, byEntity.getRemover());
        else if (event.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION) protect(event, null);
    }

    /** 액자를 때려 안의 아이템을 빼는 것. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHangingDamage(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Hanging) protect(event, event.getDamager());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHangingUse(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof Hanging) protect(event, event.getPlayer());
    }
}
