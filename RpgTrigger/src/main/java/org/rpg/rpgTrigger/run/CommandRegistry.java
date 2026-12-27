package org.rpg.rpgTrigger.run;

import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Constructor;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 게임 안에서 만든 명령어를 서버에 넣고 뺀다. 진짜 명령어라서 채팅창에 저절로 나오고, 편의 메뉴의 버튼에도 쓸 수 있다.
 * 켜진 뒤에 명령어를 넣는 방법은 spigot-api에 없어서 이름으로 찾아 부른다.
 */
public final class CommandRegistry {

    private final Plugin plugin;
    private final TabExecutor executor;
    private final CommandMap map;
    private final Map<String, Command> known;
    private final Constructor<PluginCommand> factory;
    private final Map<String, Command> own = new HashMap<>();

    /** @throws ReflectiveOperationException 이 서버에서는 명령어를 넣을 수 없으면 */
    @SuppressWarnings("unchecked")
    public CommandRegistry(Plugin plugin, TabExecutor executor) throws ReflectiveOperationException {
        this.plugin = plugin;
        this.executor = executor;
        Server server = Bukkit.getServer();
        map = (CommandMap) server.getClass().getMethod("getCommandMap").invoke(server);
        known = (Map<String, Command>) map.getClass().getMethod("getKnownCommands").invoke(map);
        factory = PluginCommand.class.getDeclaredConstructor(String.class, Plugin.class);
        factory.setAccessible(true);
    }

    /** 서버나 다른 플러그인이 쓰지 않는 명령어인지. */
    public boolean isFree(String name) {
        return own.containsKey(name) || map.getCommand(name) == null;
    }

    /** 이 명령어만 남긴다. 바뀐 것이 있으면 접속한 유저의 채팅창에도 알린다. */
    public void use(Set<String> names) {
        Set<String> gone = new HashSet<>(own.keySet());
        gone.removeAll(names);
        gone.forEach(this::remove);
        boolean changed = !gone.isEmpty();
        for (String name : names) {
            if (own.containsKey(name)) continue;
            add(name);
            changed = true;
        }
        if (changed) Bukkit.getOnlinePlayers().forEach(Player::updateCommands);
    }

    private void add(String name) {
        PluginCommand command;
        try {
            command = factory.newInstance(name, plugin);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("명령어를 만들지 못했습니다: " + name, e);
        }
        command.setDescription("트리거로 만든 명령어입니다.");
        command.setUsage("");
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        map.register(name, prefix(), command);
        own.put(name, command);
    }

    private void remove(String name) {
        Command command = own.remove(name);
        command.unregister(map);
        known.remove(name, command);
        known.remove(prefix() + ":" + name, command);
    }

    private String prefix() {
        return plugin.getName().toLowerCase(Locale.ROOT);
    }
}
