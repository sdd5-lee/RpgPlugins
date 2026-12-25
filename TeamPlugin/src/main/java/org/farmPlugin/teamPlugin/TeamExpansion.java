package org.farmPlugin.teamPlugin;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.farmPlugin.teamPlugin.api.PartyView;
import org.farmPlugin.teamPlugin.party.PartyService;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * %team_name%, %team_leader%, %team_size%. 탭 설정이 깨지지 않도록 예전 이름 team을 그대로 쓴다.
 * 탭 플러그인은 다른 스레드에서 값을 물어보므로, 메인 스레드에서 만들어 둔 복사본만 읽는다.
 */
final class TeamExpansion extends PlaceholderExpansion {

    private final PartyService service;
    private final String version;
    private volatile Map<UUID, Info> infos = Map.of();

    private record Info(String leader, int size) {
    }

    TeamExpansion(PartyService service, String version) {
        this.service = service;
        this.version = version;
    }

    /** 메인 스레드에서 1초마다 부른다. */
    void refresh() {
        Map<UUID, Info> next = new HashMap<>();
        for (PartyView party : service.allParties()) {
            Info info = new Info(service.nameOf(party.leader()), party.size());
            for (UUID member : party.members()) next.put(member, info);
        }
        infos = next;
    }

    @Override
    public String getIdentifier() {
        return "team";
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
        Info info = infos.get(player.getUniqueId());
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "name" -> info == null ? "소속 없음" : info.leader + "의 파티";
            case "leader" -> info == null ? "" : info.leader;
            case "size" -> info == null ? "0" : String.valueOf(info.size);
            default -> null;
        };
    }
}
