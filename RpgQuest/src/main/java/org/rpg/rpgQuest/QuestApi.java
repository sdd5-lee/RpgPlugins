package org.rpg.rpgQuest;

import org.bukkit.entity.Player;
import org.rpg.rpgQuest.api.Ending;
import org.rpg.rpgQuest.api.RpgQuestApi;
import org.rpg.rpgQuest.codex.CodexService;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Faction;
import org.rpg.rpgQuest.content.RpgWorld;
import org.rpg.rpgQuest.player.Players;
import org.rpg.rpgQuest.player.Progress.Log;
import org.rpg.rpgQuest.quest.QuestService;
import org.rpg.rpgQuest.story.StoryService;

import java.util.Collection;
import java.util.Set;

final class QuestApi implements RpgQuestApi {

    private final Content content;
    private final Players players;
    private final QuestService quests;
    private final CodexService codex;
    private final StoryService story;

    QuestApi(Content content, Players players, QuestService quests, CodexService codex, StoryService story) {
        this.content = content;
        this.players = players;
        this.quests = quests;
        this.codex = codex;
        this.story = story;
    }

    @Override
    public void bossKilled(Player player, String boss) {
        quests.bossKilled(player, boss);
        codex.trigger(player, CodexEntry.Trigger.BOSS, boss);
    }

    @Override
    public boolean extinguishEmber(Player player, String world) {
        return story.extinguish(player, world);
    }

    @Override
    public Set<String> getEmbers(Player player) {
        return players.get(player).all(Log.EMBERS);
    }

    @Override
    public int countEmbers(Collection<? extends Player> party) {
        return story.countEmbers(party);
    }

    @Override
    public int getEmberTotal() {
        return content.emberWorlds().size();
    }

    @Override
    public Ending finishRagnarok(Collection<? extends Player> party) {
        return story.finishRagnarok(party);
    }

    @Override
    public boolean isQuestDone(Player player, String quest) {
        return quests.isDone(player, quest);
    }

    @Override
    public boolean isWorldOpen(Player player, String world) {
        RpgWorld found = content.worlds().get(world);
        return found != null && story.isOpen(player, found);
    }

    @Override
    public String getFaction(Player player) {
        Faction faction = story.faction(player);
        return faction == null ? null : faction.id();
    }
}
