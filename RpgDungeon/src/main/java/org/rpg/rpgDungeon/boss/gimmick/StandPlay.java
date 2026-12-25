package org.rpg.rpgDungeon.boss.gimmick;

import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.boss.Ground;
import org.rpg.rpgDungeon.boss.Zone;
import org.rpg.rpgDungeon.content.Gimmick;

import java.util.List;

/** 나눠 서기. 자리마다 정한 수만큼 함께 서서 버틴다. */
final class StandPlay extends GimmickPlay {

    private List<Zone> zones = List.of();
    private int time;
    private int held;

    StandPlay(BossFight fight, Gimmick gimmick) {
        super(fight, gimmick, gimmick.time());
    }

    @Override
    public void begin() {
        zones = Ground.spots(run, gimmick.spots(), seats(), gimmick.distance()).stream().map(spot -> Zone.circle(spot, gimmick.range())).toList();
    }

    @Override
    protected void draw() {
        if (time++ % DRAW_TICKS == 0) zones.forEach(zone -> zone.draw(isFilled(zone) ? FILLED : READY, 1));
    }

    private boolean isFilled(Zone zone) {
        return run.standing().stream().filter(player -> zone.contains(player.getLocation())).count() >= perSeat();
    }

    private int filled() {
        return (int) zones.stream().filter(this::isFilled).count();
    }

    /** 그사이 쓰러진 사람이 있으면 필요한 자리도 줄어든다. */
    private int needed() {
        return Math.min(zones.size(), seats());
    }

    @Override
    protected Result play() {
        // 잠깐 벗어났다고 처음부터 다시 세지는 않는다
        held = filled() >= needed() ? held + 1 : Math.max(0, held - 1);
        return held >= gimmick.hold() ? Result.DONE : Result.GOING;
    }

    @Override
    public void end() {
        zones = List.of();
    }

    @Override
    protected String state() {
        return "자리 " + Math.min(filled(), needed()) + "/" + needed() + (perSeat() > 1 ? " (" + perSeat() + "명씩)" : "")
                + (held > 0 ? " " + held * 100 / Math.max(1, gimmick.hold()) + "%" : "");
    }

    @Override
    public String help() {
        return "자리 " + needed() + "곳" + (perSeat() > 1 ? "에 " + perSeat() + "명씩" : "") + ". " + super.help();
    }
}
