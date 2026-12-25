package org.rpg.rpgDungeon.run;

import org.bukkit.plugin.Plugin;
import org.farmPlugin.teamPlugin.api.PartyApi;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgDungeon.content.Content;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgMob.api.RpgMobApi;
import org.rpg.rpgQuest.api.RpgQuestApi;
import org.rpg.rpgStat.api.RpgStatApi;

/** 다른 모듈의 창구 모음. */
public record Services(Plugin plugin, RpgCoreApi core, RpgStatApi stats, RpgItemApi items, RpgMobApi mobs, RpgQuestApi quests, PartyApi parties,
                       Content content) {
}
