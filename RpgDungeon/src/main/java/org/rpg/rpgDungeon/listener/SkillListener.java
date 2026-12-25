package org.rpg.rpgDungeon.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Runs;
import org.rpg.rpgSkill.api.SkillCastEvent;
import org.rpg.rpgSkill.api.SkillReviveEvent;

/** RpgSkill이 있을 때만 쓴다. */
public final class SkillListener implements Listener {

    private final Runs runs;

    public SkillListener(Runs runs) {
        this.runs = runs;
    }

    @EventHandler(ignoreCancelled = true)
    public void onCast(SkillCastEvent event) {
        Run run = runs.of(event.getPlayer());
        if (run != null && !run.member(event.getPlayer()).canAct()) event.setCancelled(true);
    }

    @EventHandler
    public void onRevive(SkillReviveEvent event) {
        Run run = runs.of(event.getPlayer());
        if (run != null && run.downs().reviveNear(event.getPlayer(), event.getRange(), event.getHealthPercent())) event.setHandled(true);
    }
}
