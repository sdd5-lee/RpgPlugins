package org.rpg.rpgCore.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.file.FileSaver;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** 접속할 때 불러오고 나갈 때 저장한다. */
public final class PlayerListener implements Listener {

    private static final String LOAD_FAILED = "§c유저 정보를 불러오지 못했습니다. 잠시 후 다시 접속하고, 계속되면 관리자에게 알려 주세요.";
    private static final int GREETING_TICKS = 40;

    private final Plugin plugin;
    private final PlayerStore store;
    private final FileSaver configs;
    private final CoreService service;
    private final Map<UUID, PlayerData> loaded = new ConcurrentHashMap<>();
    /** 불러온 뒤에 파일이 바뀐 유저. 접속할 때 다시 읽는다. */
    private final Set<UUID> changed = ConcurrentHashMap.newKeySet();

    public PlayerListener(Plugin plugin, Path folder, CombatTracker combat) throws IOException {
        this.plugin = plugin;
        this.store = new PlayerStore(folder, plugin.getLogger());
        this.configs = new FileSaver(plugin.getLogger(), "RpgCore-설정");
        this.service = new CoreService(plugin, store, combat, configs, changed::add);
    }

    public CoreService service() {
        return service;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        try {
            changed.remove(event.getUniqueId());
            loaded.put(event.getUniqueId(), store.load(event.getUniqueId()));
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "유저 데이터를 불러오지 못해 접속을 막았습니다: " + event.getUniqueId(), e);
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, LOAD_FAILED);
        }
    }

    // 다른 플러그인이 접속 이벤트에서 데이터를 쓸 수 있도록 가장 먼저 처리한다
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        join(event.getPlayer());
    }

    /** 서버가 켜진 채로 플러그인이 다시 켜졌을 때도 쓴다. */
    public void join(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerData data = loaded.remove(uuid);
        if (changed.remove(uuid) || data == null) {
            try {
                data = store.load(uuid);
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "유저 데이터를 불러오지 못했습니다: " + uuid, e);
                Bukkit.getScheduler().runTask(plugin, () -> player.kickPlayer(LOAD_FAILED));
                return;
            }
        }
        service.join(player, data);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || !service.isLoaded(uuid)) return;
            int count = service.mailbox(player).size();
            if (count > 0) player.sendMessage("§e[보관함] §f받지 않은 아이템이 " + count + "칸 있습니다. §7/보관함");
        }, GREETING_TICKS);
    }

    /** 다른 플러그인이 나가는 유저의 인벤토리를 정리하기 전에 남은 지급을 끝낸다. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onLeaving(PlayerQuitEvent event) {
        service.finishPending(event.getPlayer().getUniqueId());
    }

    // 다른 플러그인이 나갈 때 바꾼 값까지 저장한다
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        service.quit(event.getPlayer());
        // 다른 곳에서 같은 계정으로 접속하던 중이면 방금 저장한 내용을 다시 읽게 한다
        loaded.remove(event.getPlayer().getUniqueId());
    }

    public void saveDirty() {
        service.saveDirty();
    }

    /** 남은 지급과 저장을 모두 끝낸다. */
    public void close() {
        Bukkit.getOnlinePlayers().forEach(service::quit);
        store.close();
        configs.close();
    }
}
