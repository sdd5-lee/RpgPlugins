package org.rpg.rpgHud.pack;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.rpg.rpgHud.HudSettings;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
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

    private final Logger logger;
    private final Set<UUID> loaded = new HashSet<>();
    private HudSettings.Pack settings;
    private byte[] file;
    private byte[] hash;
    private PackServer server;
    private int port;

    public PackService(Logger logger, HudSettings.Pack settings, byte[] file) {
        this.logger = logger;
        this.settings = settings;
        setFile(file);
    }

    public boolean hasPack(Player player) {
        return loaded.contains(player.getUniqueId());
    }

    /** 웹 서버를 켜고, 접속해 있는 유저에게 보낸다. */
    public void start() {
        restartServer();
        Bukkit.getOnlinePlayers().forEach(this::send);
    }

    public void stop() {
        if (server != null) server.stop();
        server = null;
    }

    public void configure(HudSettings.Pack next) {
        HudSettings.Pack before = settings;
        settings = next;
        if (next.equals(before)) return;
        if (isServing() != (server != null) || next.port() != port) restartServer();
        if (next.send() && !before.send()) Bukkit.getOnlinePlayers().forEach(this::send);
        if (!next.send()) Bukkit.getOnlinePlayers().forEach(this::remove);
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

    private boolean isServing() {
        return settings.send() && settings.url().isEmpty();
    }

    private void restartServer() {
        stop();
        port = settings.port();
        if (!isServing()) return;
        try {
            server = new PackServer(port);
            server.serve(path(), file);
            logger.info("리소스팩을 포트 " + port + "(TCP)에서 내려 줍니다.");
        } catch (IOException e) {
            logger.log(Level.WARNING, "포트 " + port + "을(를) 열 수 없어 리소스팩을 보내지 못합니다. 체력과 버프는 글자로 보입니다. config.yml의 pack.port를 다른 숫자로 바꿔 주세요.", e);
        }
    }

    private String path() {
        return "/" + HexFormat.of().formatHex(hash) + ".zip";
    }

    /** 이 유저가 받을 주소. 보낼 수 없으면 null. */
    public String address(Player player) {
        if (!settings.send()) return null;
        if (!settings.url().isEmpty()) return settings.url();
        if (server == null) return null;
        String host = settings.address().isEmpty() ? joinedHost(player) : settings.address();
        return "http://" + (host.contains(":") ? "[" + host + "]" : host) + ":" + port + path();
    }

    /** 유저가 접속할 때 적은 주소. Paper에만 있는 메서드라 이름으로 찾는다. */
    private static String joinedHost(Player player) {
        try {
            if (player.getClass().getMethod("getVirtualHost").invoke(player) instanceof InetSocketAddress address) {
                String host = address.getHostString().replaceAll("\0.*", ""); // 모드가 뒤에 붙이는 글자
                if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
                if (!host.isEmpty()) return host;
            }
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException ignored) {
            // 아래의 주소를 쓴다
        }
        return Bukkit.getIp().isEmpty() ? "127.0.0.1" : Bukkit.getIp();
    }

    private void send(Player player) {
        String address = address(player);
        if (address != null) player.addResourcePack(ID, address, hash, settings.message(), settings.required());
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
        player.removeResourcePack(ID);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        send(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        loaded.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (!ID.equals(event.getID())) return;
        Player player = event.getPlayer();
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
                logger.warning(player.getName() + "이(가) 리소스팩을 받지 못했습니다(" + event.getStatus() + "). 이 주소가 밖에서 열리는지 확인해 주세요: " + address(player));
            }
        }
    }
}
