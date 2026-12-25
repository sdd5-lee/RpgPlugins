package org.rpg.rpgCore.guide;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 관리자 명령어 모음. 플러그인을 바꾸면 함께 바뀌도록 서버 폴더에 복사하지 않고 jar 안의 admin-commands.yml을 읽는다. */
public record AdminGuide(List<Group> groups) {

    private static final String FILE = "admin-commands.yml";

    /** @param plugin 이 플러그인이 켜져 있을 때만 보인다. null이면 언제나 보인다 */
    public record Group(String name, String plugin, Material icon, List<Entry> entries) {

        /** 이 유저가 쓸 수 있는 명령어. */
        List<Entry> visibleTo(Player player) {
            if (plugin != null && !Bukkit.getPluginManager().isPluginEnabled(plugin)) return List.of();
            return entries.stream().filter(entry -> entry.isAllowed(player)).toList();
        }
    }

    /**
     * @param use 쓰는 법. 꼭 적는 것은 {@code <>}, 빼도 되는 것은 {@code []}로 감싼다
     * @param run 누르면 바로 실행할지. 아니면 채팅창에 넣어 준다
     */
    public record Entry(String use, String help, boolean run) {

        public String root() {
            return use.substring(1).split(" ", 2)[0];
        }

        /** 채팅창에 넣을 글. 유저가 채워야 하는 곳의 앞까지. */
        public String typed() {
            return use.split("[<\\[]", 2)[0];
        }

        boolean isAllowed(Player player) {
            PluginCommand command = Bukkit.getPluginCommand(root());
            // 마인크래프트의 명령어는 여기서 찾을 수 없고, 권한은 실행할 때 서버가 본다
            return command == null || command.testPermissionSilent(player);
        }
    }

    public static AdminGuide load(Plugin plugin) {
        try (InputStream in = Objects.requireNonNull(plugin.getResource(FILE), FILE);
             InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return parse(YamlConfiguration.loadConfiguration(reader).getMapList("groups"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static AdminGuide parse(List<Map<?, ?>> groups) {
        List<Group> result = new ArrayList<>();
        for (Map<?, ?> group : groups) {
            List<Entry> entries = ((List<?>) group.get("commands")).stream().map(entry -> (Map<?, ?>) entry)
                    .map(entry -> new Entry((String) entry.get("use"), (String) entry.get("help"), Boolean.TRUE.equals(entry.get("run")))).toList();
            result.add(new Group((String) group.get("name"), (String) group.get("plugin"), Material.valueOf((String) group.get("icon")), entries));
        }
        return new AdminGuide(List.copyOf(result));
    }

    List<Group> visibleTo(Player player) {
        return groups.stream().filter(group -> !group.visibleTo(player).isEmpty()).toList();
    }

    /** 이름, 쓰는 법, 설명에 이 글자가 들어 있는 명령어. */
    public List<Entry> search(Player player, String text) {
        return groups.stream().flatMap(group -> group.visibleTo(player).stream()
                .filter(entry -> group.name().contains(text) || entry.use().contains(text) || entry.help().contains(text))).toList();
    }
}
