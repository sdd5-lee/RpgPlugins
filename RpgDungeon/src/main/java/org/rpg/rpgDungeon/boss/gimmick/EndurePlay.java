package org.rpg.rpgDungeon.boss.gimmick;

import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.run.Text;

/** 버티기. 보스는 계속 공격한다. */
final class EndurePlay extends GimmickPlay {

    EndurePlay(BossFight fight, Gimmick gimmick) {
        super(fight, gimmick, fight.arena().settings().gimmicks().endureTime());
    }

    @Override
    public void begin() {
    }

    @Override
    protected Result play() {
        return Result.GOING;
    }

    @Override
    protected Result timeOver() {
        return Result.DONE;
    }

    @Override
    public void end() {
    }

    @Override
    protected String state() {
        return "버티기";
    }

    @Override
    public String help() {
        return (arena.players() > 1 ? "혼자 남았습니다. " : "") + Text.time(arena.settings().gimmicks().endureTime()) + " 동안 쓰러지지 말고 버티세요";
    }

    @Override
    public boolean isStill() {
        return false;
    }

    @Override
    public boolean isGuarded() {
        return true;
    }

    @Override
    public boolean needsPartner() {
        return false;
    }
}
