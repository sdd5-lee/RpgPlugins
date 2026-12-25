package org.rpg.rpgQuest.link;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.rpg.rpgMob.api.MobView;
import org.rpg.rpgMob.api.RpgMobApi;
import org.rpg.rpgMob.api.RpgMobKillEvent;
import org.rpg.rpgQuest.codex.CodexService;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.player.Players;
import org.rpg.rpgQuest.quest.QuestService;

import java.util.Set;

/** RpgMob이 있을 때만 불러온다. 경험치를 나눠 받은 파티원도 함께 잡은 것으로 센다. */
public final class RpgMobs implements Mobs, Listener {

    private final RpgMobApi api;
    private final Players players;
    private final QuestService quests;
    private final CodexService codex;

    public RpgMobs(RpgMobApi api, Players players, QuestService quests, CodexService codex) {
        this.api = api;
        this.players = players;
        this.quests = quests;
        this.codex = codex;
    }

    @Override
    public Set<String> ids() {
        return api.getMobIds();
    }

    @Override
    public String idOf(Entity entity) {
        MobView mob = api.getMob(entity);
        return mob == null ? null : mob.id();
    }

    @EventHandler
    public void onKill(RpgMobKillEvent event) {
        MobView mob = event.getMob();
        for (Player player : event.getSharers()) {
            if (!players.isLoaded(player)) continue;
            quests.mobKilled(player, mob.id(), mob.level(), mob.elite());
            codex.trigger(player, CodexEntry.Trigger.MOB, mob.id());
        }
    }
}
