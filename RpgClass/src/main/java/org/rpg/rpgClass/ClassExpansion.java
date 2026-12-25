package org.rpg.rpgClass;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.rpg.rpgClass.core.ClassService;

import java.util.Locale;

/** %rpgclass_name%, %rpgclass_title%, %rpgclass_stage%. 탭 플러그인은 다른 스레드에서 물어볼 수 있다. */
final class ClassExpansion extends PlaceholderExpansion {

    private final ClassService service;
    private final String version;

    ClassExpansion(ClassService service, String version) {
        this.service = service;
        this.version = version;
    }

    @Override
    public String getIdentifier() {
        return "rpgclass";
    }

    @Override
    public String getAuthor() {
        return "RpgPlugins";
    }

    @Override
    public String getVersion() {
        return version;
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) return "";
        ClassService.Shown shown = service.shown(player.getUniqueId());
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "name" -> shown == null ? "직업 없음" : shown.name();
            case "title" -> shown == null ? "직업 없음" : shown.title();
            case "stage" -> shown == null ? "0" : String.valueOf(shown.stage());
            default -> null;
        };
    }
}
