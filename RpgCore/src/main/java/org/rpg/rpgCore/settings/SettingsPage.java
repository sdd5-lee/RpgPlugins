package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;

import java.util.List;
import java.util.function.Supplier;

/**
 * /서버설정에 나오는 모듈 하나.
 *
 * @param id         플러그인 이름
 * @param name       보여 줄 이름
 * @param permission 열 수 있는 권한
 */
public record SettingsPage(String id, String name, Material icon, String permission, List<String> help, Opener opener) {

    @FunctionalInterface
    public interface Opener {
        /** @param back 뒤로 갈 때 할 일. 없으면 null */
        void open(Player player, Runnable back);
    }

    /** 설정 파일 하나를 고치는 첫 창. 파일을 직접 고친 뒤 다시 읽는 버튼이 함께 나온다. */
    public static SettingsPage of(Plugin plugin, RpgCoreApi core, String name, Material icon, String permission,
                                  ConfigFile file, List<Field> fields, String... help) {
        return of(plugin, core, name, icon, permission, file, file::reload, fields, help);
    }

    /**
     * 파일이 여러 개인 모듈.
     *
     * @param file   첫 창의 칸이 고치는 파일
     * @param reload 파일을 모두 다시 읽고 잘못 적힌 곳을 돌려준다. 읽을 수 없으면 {@link IllegalArgumentException}을 던진다
     */
    public static SettingsPage of(Plugin plugin, RpgCoreApi core, String name, Material icon, String permission,
                                  ConfigFile file, Supplier<List<String>> reload, List<Field> fields, String... help) {
        Editing editing = new Editing(plugin, core, permission);
        return new SettingsPage(plugin.getName(), name, icon, permission, List.of(help),
                (player, back) -> new SettingsMenu(editing, "§8설정: " + name, file, fields, back)
                        .withAction(Menu.button(Material.CLOCK, "§f파일에서 다시 읽기", List.of("§7설정 파일을 직접 고쳤을 때 누릅니다.")), viewer -> reload(viewer, reload))
                        .open(player));
    }

    private static void reload(Player player, Supplier<List<String>> reload) {
        List<String> problems = reload.get();
        player.sendMessage(problems.isEmpty() ? "§a[설정] 다시 읽었습니다." : "§e[설정] 다시 읽었습니다. 잘못된 값이 " + problems.size() + "개 있습니다.");
        problems.forEach(problem -> player.sendMessage("§7- " + problem));
    }
}
