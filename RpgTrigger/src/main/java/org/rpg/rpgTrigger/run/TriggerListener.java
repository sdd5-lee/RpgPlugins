package org.rpg.rpgTrigger.run;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.rpg.rpgTrigger.RpgTrigger;
import org.rpg.rpgTrigger.content.BlockSpot;
import org.rpg.rpgTrigger.content.Trigger;
import org.rpg.rpgTrigger.content.Triggers.ClickTrigger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** 블록 클릭과 구역 완드. */
public final class TriggerListener implements Listener {

    /** 누르고 있으면 클릭이 계속 들어온다. */
    private static final long CLICK_INTERVAL = 500_000_000L;

    private final Supplier<Map<BlockSpot, List<ClickTrigger>>> clicks;
    private final TriggerRunner runner;
    private final AreaWatcher watcher;
    private final AreaWand wand;
    private final BiConsumer<Player, Trigger> openEditor;
    private final Map<UUID, Long> lastClick = new HashMap<>();

    /** @param openEditor 관리자가 웅크리고 우클릭했을 때 고치는 창을 연다 */
    public TriggerListener(Supplier<Map<BlockSpot, List<ClickTrigger>>> clicks, TriggerRunner runner, AreaWatcher watcher, AreaWand wand,
                           BiConsumer<Player, Trigger> openEditor) {
        this.clicks = clicks;
        this.runner = runner;
        this.watcher = watcher;
        this.wand = wand;
        this.openEditor = openEditor;
    }

    /** 블록을 쓰지 못하게 보호한 마을(WorldGuard)에서도 눌리도록, 보호하는 플러그인보다 먼저 받는다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClick(PlayerInteractEvent event) {
        boolean left = event.getAction() == Action.LEFT_CLICK_BLOCK;
        if (!left && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        boolean admin = player.hasPermission(RpgTrigger.PERMISSION);
        if (admin && wand.is(event.getItem())) {
            event.setCancelled(true);
            wand.choose(player, event.getClickedBlock(), left);
            return;
        }
        List<ClickTrigger> found = clicks.get().getOrDefault(BlockSpot.of(event.getClickedBlock()), List.of()).stream()
                .filter(click -> left ? click.left() : click.right()).toList();
        if (found.isEmpty()) return;
        // 왼손의 클릭도 막아야 문이 열리거나 왼손의 블록이 놓이지 않는다
        if (found.stream().noneMatch(ClickTrigger::keepUse)) event.setCancelled(true);
        else event.setUseItemInHand(Event.Result.DENY);
        if (event.getHand() != EquipmentSlot.HAND) return;
        long now = System.nanoTime();
        Long last = lastClick.get(player.getUniqueId());
        if (last != null && now - last < CLICK_INTERVAL) return;
        lastClick.put(player.getUniqueId(), now);
        if (admin && !left && player.isSneaking()) openEditor.accept(player, found.getFirst().trigger());
        else found.forEach(click -> runner.start(player, click.trigger(), List.of()));
    }

    /** 접속한 자리가 구역 안이어도 바로 움직이지 않는다. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        watcher.settle(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastClick.remove(event.getPlayer().getUniqueId());
        watcher.forget(event.getPlayer());
        wand.forget(event.getPlayer());
    }
}
