package org.rpg.rpgClass.listener;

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
import org.bukkit.plugin.Plugin;
import org.rpg.rpgClass.core.ClassService;
import org.rpg.rpgClass.gui.ChooseMenu;
import org.rpg.rpgClass.item.ChangeTicket;
import org.rpg.rpgStat.api.RpgStatChangeEvent;

import java.util.logging.Level;

/** 접속과 퇴장, 스탯 변화, 직업 변경권 사용. */
public final class PlayerListener implements Listener {

    private final Plugin plugin;
    private final ClassService service;
    private final ChangeTicket ticket;

    public PlayerListener(Plugin plugin, ClassService service, ChangeTicket ticket) {
        this.plugin = plugin;
        this.service = service;
        this.ticket = ticket;
    }

    // RpgStat과 RpgCore(LOWEST)보다 늦고 RpgSkill(HIGH)보다 빨라야 접속할 때마다 직업 스킬이 새로 열린 것으로 보이지 않는다
    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent event) {
        join(event.getPlayer());
        if (service.isLoaded(event.getPlayer()) && service.definition(event.getPlayer()) == null) {
            event.getPlayer().sendMessage("§e[직업] §f아직 직업이 없습니다. §7/직업");
        }
    }

    public void join(Player player) {
        try {
            service.join(player);
        } catch (IllegalStateException e) {
            // RpgCore가 데이터를 읽지 못해 곧 내보낼 유저다
            plugin.getLogger().log(Level.WARNING, "직업을 불러오지 못했습니다: " + player.getUniqueId(), e);
        }
    }

    // RpgStat이 MONITOR에서 저장하기 전에 정리한다
    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        service.quit(event.getPlayer());
    }

    @EventHandler
    public void onStatChange(RpgStatChangeEvent event) {
        if (event.getEntity() instanceof Player player) service.updateBonus(player, event.getStats());
    }

    // 허공을 우클릭한 이벤트는 처음부터 취소된 상태로 오므로 ignoreCancelled를 쓰지 않고 아이템 사용이 막혔는지 본다
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.useItemInHand() == Event.Result.DENY || !ticket.isTicket(event.getItem())) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND && service.isLoaded(event.getPlayer())) new ChooseMenu(plugin, service).open(event.getPlayer());
    }
}
