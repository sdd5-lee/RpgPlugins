package org.rpg.rpgDungeon.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.rpg.rpgDungeon.run.Arenas;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgSkill.api.BasicAttackEvent;
import org.rpg.rpgSkill.api.SkillCastEvent;
import org.rpg.rpgSkill.api.SkillReviveEvent;

/** RpgSkill이 있을 때만 쓴다. */
public final class SkillListener implements Listener {

    private final Arenas arenas;

    public SkillListener(Arenas arenas) {
        this.arenas = arenas;
    }

    @EventHandler(ignoreCancelled = true)
    public void onCast(SkillCastEvent event) {
        if (!arenas.canAct(event.getPlayer())) event.setCancelled(true);
    }

    /** 쓰러졌거나 붙잡혔거나 기믹의 물건을 든 동안에는 활과 지팡이도 쏘지 못한다. */
    @EventHandler(ignoreCancelled = true)
    public void onBasicAttack(BasicAttackEvent event) {
        if (!arenas.canAct(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onRevive(SkillReviveEvent event) {
        Run run = arenas.runs().of(event.getPlayer());
        if (run != null && run.downs().reviveNear(event.getPlayer(), event.getRange(), event.getHealthPercent())) event.setHandled(true);
    }
}
