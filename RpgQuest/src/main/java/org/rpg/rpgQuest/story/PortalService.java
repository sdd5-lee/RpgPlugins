package org.rpg.rpgQuest.story;

import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Portal;
import org.rpg.rpgQuest.content.RpgWorld;
import org.rpg.rpgQuest.content.Warp;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 포털에 들어온 유저를 다른 세계로, 인물과 대화한 유저를 그 인물이 정한 곳으로 보낸다. */
public final class PortalService {

    private final RpgCoreApi core;
    private final Content content;
    private final StoryService story;
    /** 지금 들어가 있는 포털. 한 번 나갔다가 다시 들어와야 또 움직인다. */
    private final Map<UUID, String> inside = new HashMap<>();

    public PortalService(RpgCoreApi core, Content content, StoryService story) {
        this.core = core;
        this.content = content;
        this.story = story;
    }

    /** 자주 부른다. 포털은 작아서 1초에 한 번이면 지나칠 수 있다. */
    public void tick(Player player) {
        Portal portal = at(player);
        String before = remember(player, portal);
        if (portal == null || portal.id().equals(before) || player.isDead()) return;
        RpgWorld world = content.worlds().get(portal.to());
        if (world == null) return;
        String problem = story.travel(player, world);
        if (problem != null) core.sendNotice(player, "§c[세계] " + problem);
        else remember(player, at(player)); // 도착한 자리가 다른 포털 안이면 바로 되돌아가지 않게 한다
    }

    /** 갈 수 없으면 이유를 알린다. */
    public void warp(Player player, Warp warp) {
        List<String> problems = story.warp(player, warp);
        problems.forEach(problem -> core.sendNotice(player, "§c[이동] " + problem));
        if (problems.isEmpty()) remember(player, at(player)); // 도착한 자리가 포털 안이어도 바로 또 움직이지 않게 한다
    }

    /** 접속한 자리가 포털 안이어도 바로 움직이지 않게 한다. */
    public void join(Player player) {
        remember(player, at(player));
    }

    public void quit(Player player) {
        inside.remove(player.getUniqueId());
    }

    private String remember(Player player, Portal portal) {
        return portal == null ? inside.remove(player.getUniqueId()) : inside.put(player.getUniqueId(), portal.id());
    }

    private Portal at(Player player) {
        for (Portal portal : content.portals().all()) if (portal.at() != null && portal.at().contains(player.getLocation())) return portal;
        return null;
    }
}
