package org.rpg.rpgSkill.hotbar;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.ActionBar;
import org.rpg.rpgSkill.cast.Targets;
import org.rpg.rpgSkill.combat.BasicAttacks;
import org.rpg.rpgSkill.player.SkillService;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 무기를 든 채 누른 클릭, 버리기, 손 바꾸기로 스킬을 쓴다. 좌클릭은 모든 직업의 기본 공격이다.
 * 등록한 스킬이 없는 조작은 바닐라 그대로 둔다.
 */
public final class KeyListener implements Listener {

    /** Paper에만 있는 이벤트라 이름으로 찾는다. */
    private static final String ATTACK_START_EVENT = "io.papermc.paper.event.player.PrePlayerAttackEntityEvent";
    /** 버리기 키를 누르면 팔을 휘두르는 동작이 따라올 수 있다. 그것을 좌클릭으로 보지 않는 시간(틱). */
    private static final int DROP_SWING = 2;

    /** 유저마다 마지막 조작의 시각과 창의 상태. */
    private static final class State {
        private int noSwingUntil;
        private int noRightUntil;
        private int windowTick;
        private float charge = 1;
        private ItemStack stabber;
    }

    private final Plugin plugin;
    private final SkillService service;
    private final HotbarListener hotbar;
    private final BasicAttacks basics;
    private final Map<UUID, State> states = new HashMap<>();
    private int clock = 100;

    public KeyListener(Plugin plugin, SkillService service, HotbarListener hotbar, BasicAttacks basics) {
        this.plugin = plugin;
        this.service = service;
        this.hotbar = hotbar;
        this.basics = basics;
    }

    /** 활과 지팡이로는 바로 앞의 적도 직접 때리지 않고 쏜다. */
    public void replaceMelee() {
        try {
            Class<? extends Event> type = Class.forName(ATTACK_START_EVENT).asSubclass(Event.class);
            var attacked = type.getMethod("getAttacked");
            Bukkit.getPluginManager().registerEvent(type, this, EventPriority.HIGH, (listener, event) -> {
                Player player = ((PlayerEvent) event).getPlayer();
                if (!basics.isRanged(player)) return;
                try {
                    if (attacked.invoke(event) instanceof LivingEntity victim && Targets.isEnemy(victim)) ((Cancellable) event).setCancelled(true);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }, plugin, true);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("이 서버에는 공격 시작 이벤트가 없어, 활과 지팡이로 가까운 적을 때리면 직접 때리는 피해도 들어갑니다.");
        }
    }

    public void forget(Player player) {
        states.remove(player.getUniqueId());
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), key -> new State());
    }

    /** 1틱마다 부른다. */
    public void tick() {
        clock++;
        for (Player player : Bukkit.getOnlinePlayers()) watchStab(player);
    }

    /**
     * 창의 찌르기는 빗나가면 아무 이벤트도 부르지 않는다. 공격 충전율이 떨어진 것으로 알아챈다.
     * 무기를 바꿔도 충전율이 떨어지므로 같은 창을 계속 들고 있을 때만 본다.
     */
    private void watchStab(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.TRIDENT || !"spear".equals(service.weaponType(hand))) { // 삼지창은 찌르지 않고 휘두른다
            State old = states.get(player.getUniqueId());
            if (old != null) old.stabber = null;
            return;
        }
        State state = state(player);
        float charge = player.getAttackCooldown();
        boolean same = hand.equals(state.stabber);
        if (same && charge < state.charge) swing(player);
        if (!same) state.stabber = hand.clone();
        state.charge = charge;
    }

    // ==========================================
    // 누르기
    // ==========================================

    /** 이 조작에 등록한 스킬이 있고, 1번의 무기를 들고 있는지. */
    private boolean uses(Player player, SkillKey key) {
        return hotbar.isLocked(player) && player.getInventory().getHeldItemSlot() == SkillService.WEAPON_SLOT
                && service.equipped(player, key.ordinal()) != null
                && service.holdsWeapon(player);
    }

    /** 시전했으면 true. 못 했으면 이유를 보여 준다. */
    private boolean press(Player player, SkillKey key) {
        String problem = service.pressSlot(player, key.ordinal());
        if (problem != null) ActionBar.send(player, "§c" + problem);
        return problem == null;
    }

    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled 대신 아이템 사용이 막혔는지를 본다.
    // 던전의 룬 돌이나 트리거처럼 블록에 붙은 일과 무기의 우클릭 능력이 먼저 처리되도록 나중에 본다
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        State state = state(player);
        state.noSwingUntil = clock;
        if (event.useItemInHand() == Event.Result.DENY) {
            state.noRightUntil = clock;
            return;
        }
        // 문이나 상자는 그대로 연다. 웅크리면 블록을 열지 않으므로 스킬이 나간다
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.useInteractedBlock() != Event.Result.DENY
                && event.getClickedBlock() != null && event.getClickedBlock().getType().isInteractable() && !player.isSneaking()) return;
        SkillKey key = player.isSneaking() ? SkillKey.SNEAK_RIGHT : SkillKey.RIGHT;
        if (!uses(player, key) || key == SkillKey.RIGHT && service.blocksWithWeapon(player)) return;
        event.setCancelled(true); // 바닐라의 활을 당기거나 창으로 돌진하지 않게 한다
        if (state.noRightUntil >= clock) return;
        press(player, key);
    }

    /** NPC와 대화하는 우클릭 뒤에는 아이템을 쓰는 우클릭이 한 번 더 들어온다. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRightClickEntity(PlayerInteractEntityEvent event) {
        if (event.isCancelled()) state(event.getPlayer()).noRightUntil = clock + 1;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        if (state(event.getPlayer()).noSwingUntil < clock) swing(event.getPlayer());
    }

    /** 좌클릭 한 번. 웅크렸으면 스킬을 먼저 쓰고, 쓸 수 없으면 기본 공격이 나간다. */
    private void swing(Player player) {
        if (player.isSneaking() && uses(player, SkillKey.SNEAK_LEFT) && press(player, SkillKey.SNEAK_LEFT)) return;
        basics.swing(player);
    }

    // 버릴 수 없는 직업 무기로도 스킬이 나가도록 가장 먼저 본다
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        ItemStack dropped = event.getItemDrop().getItemStack();
        // 창에서 버린 아이템도 같은 이벤트로 들어온다. 그때는 진짜로 버리는 것이다
        if (state(player).windowTick == clock || !player.getInventory().getItemInMainHand().getType().isAir()) return;
        if (player.getInventory().getHeldItemSlot() != SkillService.WEAPON_SLOT || !hotbar.isLocked(player)
                || service.equipped(player, SkillKey.DROP.ordinal()) == null || !service.isClassWeapon(player, dropped)) return;
        event.setCancelled(true);
        state(player).noSwingUntil = clock + DROP_SWING;
        // 이벤트가 끝나야 무기가 손으로 돌아온다
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead() || !uses(player, SkillKey.DROP)) return;
            press(player, SkillKey.DROP);
            service.dropAbility(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWindowClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) state(player).windowTick = clock;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        SkillKey key = player.isSneaking() ? SkillKey.SNEAK_SWAP : SkillKey.SWAP;
        if (!uses(player, key) || !service.isClassWeapon(player, player.getInventory().getItemInMainHand())) return;
        event.setCancelled(true);
        press(player, key);
    }
}
