package org.rpg.rpgDungeon.boss.gimmick;

import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.boss.Ground;
import org.rpg.rpgDungeon.boss.Zone;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.look.SpotMark;

import java.util.List;

/** 유인하기. 보스가 정한 자리에 들어오면 해낸 것이다. */
final class LurePlay extends GimmickPlay {

    /** 자리를 정하지 않았을 때 둘레에서 고르는 수. */
    private static final int CHOICES = 4;

    private Zone zone;
    private SpotMark mark;

    LurePlay(BossFight fight, Gimmick gimmick) {
        super(fight, gimmick, gimmick.time());
    }

    @Override
    public void begin() {
        List<Zone> choices = Ground.spots(arena, gimmick.spots(), CHOICES, gimmick.distance()).stream().map(spot -> Zone.circle(spot, gimmick.range())).toList();
        // 이미 서 있는 자리는 고르지 않는다
        zone = choices.stream().filter(choice -> !choice.contains(fight.entity().getLocation())).findAny().orElse(choices.getFirst());
        mark = mark(zone);
    }

    @Override
    protected void draw() {
        mark.show(SpotMark.READY);
    }

    @Override
    protected Result play() {
        return zone.contains(fight.entity().getLocation()) ? Result.DONE : Result.GOING;
    }

    @Override
    public void end() {
        mark.remove();
    }

    @Override
    protected String state() {
        return "자리까지 " + (int) Math.ceil(Math.max(0, zone.origin().distance(fight.entity().getLocation()) - zone.range())) + "블록";
    }
}
