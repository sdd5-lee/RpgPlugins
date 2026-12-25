package org.rpg.rpgHud.pack;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgHud.HudSettings;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 리소스팩을 유저에게 보내고, 누가 받았는지 기억한다. */
public final class PackService implements Listener {

    /** 다른 플러그인의 리소스팩과 함께 쓸 수 있게 하는 우리 팩의 이름. */
    private static final UUID ID = UUID.nameUUIDFromBytes("rpghud".getBytes(StandardCharsets.UTF_8));

    /** 접속하고 나서 보내기까지. 월드를 불러오는 화면과 겹치면 받을지 묻는 창이 뜨지 않을 수 있다. */
    private static final long JOIN_DELAY = 20;
    /** 이만큼 지나도 대답이 없으면 묻는 창이 다른 창에 가려 사라진 것으로 보고 한 번 더 보낸다. */
    private static final long ANSWER_WAIT = 200;

    private final Plugin plugin;
    private final Logger logger;
    private final Set<UUID> loaded = new HashSet<>();
    /** 보냈지만 아직 아무 대답이 없는 유저. */
    private final Set<UUID> unanswered = new HashSet<>();
    private HudSettings.Pack settings;
    private byte[] file;
    private byte[] hash;
    private PackServer server;

    public PackService(Plugin plugin, HudSettings.Pack settings, byte[] file) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.settings = settings;
        setFile(file);
    }

    public boolean hasPack(Player player) {
        return loaded.contains(player.getUniqueId());
    }

    /** 서버 포트로 내려 줄 준비를 하고, 접속해 있는 유저에게 보낸다. */
    public void start() {
        PackServer next = new PackServer();
        next.serve(path(), file);
        try {
            next.start();
            server = next;
        } catch (ReflectiveOperationException e) {
            logger.log(Level.WARNING, "이 서버에서는 리소스팩을 직접 내려 줄 수 없습니다. config.yml의 pack.url을 적기 전에는 체력과 버프가 글자로 보입니다.", e);
        }
        Bukkit.getOnlinePlayers().forEach(this::send);
    }

    public void stop() {
        if (server == null) return;
        try {
            server.stop();
        } catch (ReflectiveOperationException e) {
            logger.log(Level.WARNING, "리소스팩을 내려 주는 기능을 끄지 못했습니다.", e);
        }
        server = null;
    }

    public void configure(HudSettings.Pack next) {
        HudSettings.Pack before = settings;
        settings = next;
        if (next.send() && !before.send()) Bukkit.getOnlinePlayers().forEach(this::send);
        if (!next.send() && before.send()) Bukkit.getOnlinePlayers().forEach(this::remove);
    }

    /** 새로 만든 리소스팩으로 바꿔서 다시 보낸다. */
    public void replace(byte[] next) {
        setFile(next);
        // 이전 그림의 글자를 새 그림으로 읽지 않게, 새것을 받을 때까지는 글자로 보여 준다
        loaded.clear();
        if (server != null) server.serve(path(), file);
        Bukkit.getOnlinePlayers().forEach(this::send);
    }

    private void setFile(byte[] next) {
        file = next;
        hash = PackFiles.sha1(next);
    }

    private String path() {
        return "/" + HexFormat.of().formatHex(hash) + ".zip";
    }

    /** 이 유저가 받을 주소. 보낼 수 없으면 null. */
    public String address(Player player) {
        if (!settings.send()) return null;
        if (!settings.url().isEmpty()) return settings.url();
        if (server == null) return null;
        return "http://" + (settings.address().isEmpty() ? joinedAddress(player) : settings.address()) + path();
    }

    /** 유저가 접속할 때 쓴 주소와 포트. Paper에만 있는 메서드라 이름으로 찾는다. */
    private static String joinedAddress(Player player) {
        try {
            if (Class.forName("com.destroystokyo.paper.network.NetworkClient").getMethod("getVirtualHost").invoke(player) instanceof InetSocketAddress address) {
                String host = address.getHostString().replaceAll("\0.*", ""); // 모드가 뒤에 붙이는 글자
                if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
                if (!host.isEmpty()) return (host.contains(":") ? "[" + host + "]" : host) + ":" + address.getPort();
            }
        } catch (ReflectiveOperationException ignored) {
            // 아래의 주소를 쓴다
        }
        return (Bukkit.getIp().isEmpty() ? "127.0.0.1" : Bukkit.getIp()) + ":" + Bukkit.getPort();
    }

    private void send(Player player) {
        String address = address(player);
        if (address == null) return;
        unanswered.add(player.getUniqueId());
        player.addResourcePack(ID, address, hash, settings.message(), settings.required());
    }

    /**
     * 유저가 직접 받겠다고 했을 때 보낸다. 한 번 거절한 클라이언트는 꼭 받아야 하는 리소스팩만 다시 물어본다.
     *
     * @return 보낼 수 없는 상태면 false
     */
    public boolean sendAgain(Player player) {
        String address = address(player);
        if (address == null) return false;
        player.addResourcePack(ID, address, hash, settings.message() + "\n§e여기서 거절하면 서버에서 나가집니다.", true);
        return true;
    }

    private void remove(Player player) {
        loaded.remove(player.getUniqueId());
        unanswered.remove(player.getUniqueId());
        player.removeResourcePack(ID);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !hasPack(player)) send(player);
        }, JOIN_DELAY);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && unanswered.contains(player.getUniqueId())) send(player);
        }, JOIN_DELAY + ANSWER_WAIT);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        loaded.remove(event.getPlayer().getUniqueId());
        unanswered.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (!ID.equals(event.getID())) return;
        Player player = event.getPlayer();
        unanswered.remove(player.getUniqueId());
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> loaded.add(player.getUniqueId());
            case ACCEPTED, DOWNLOADED -> {
                // 아직 받는 중이다
            }
            case DISCARDED -> loaded.remove(player.getUniqueId());
            case DECLINED -> {
                loaded.remove(player.getUniqueId());
                player.sendMessage("§e[화면] 리소스팩을 받지 않아 체력과 버프를 글자로 보여 줍니다. §f/리소스팩§e으로 받을 수 있습니다.");
            }
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> {
                loaded.remove(player.getUniqueId());
                player.sendMessage("§e[화면] 리소스팩을 받지 못해 체력과 버프를 글자로 보여 줍니다. §f/리소스팩§e으로 다시 받을 수 있습니다.");
                logger.warning(player.getName() + "이(가) 리소스팩을 받지 못했습니다(" + event.getStatus() + "). 이 유저의 컴퓨터에서 이 주소가 열리는지 확인해 주세요: " + address(player));
            }
        }
    }
}
