package org.rpg.rpgDungeon.boss.gimmick;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.boss.Ground;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.run.Device;
import org.rpg.rpgDungeon.run.Sequence;

import java.util.List;

/** 순서 맞추기. 틀리면 새 순서를 다시 보여 준다. */
final class OrderPlay extends GimmickPlay {

    private List<Device> devices = List.of();
    private Sequence sequence;
    private boolean done;

    OrderPlay(BossFight fight, Gimmick gimmick) {
        super(fight, gimmick, gimmick.time());
    }

    @Override
    public void begin() {
        devices = Ground.spots(arena, gimmick.spots(), gimmick.count(), gimmick.distance()).stream().map(spot -> Device.place(arena, spot, gimmick.block())).toList();
        sequence = new Sequence(devices);
        sequence.restart(devices.size());
    }

    @Override
    protected Result play() {
        if (done) return Result.DONE;
        sequence.tick();
        return Result.GOING;
    }

    @Override
    protected boolean isPaused() {
        return sequence.isShowing();
    }

    @Override
    public boolean click(Player player, Block block) {
        if (isWarning()) return false;
        Sequence.Answer answer = sequence.press(block);
        if (answer == Sequence.Answer.WRONG) sequence.restart(devices.size());
        if (answer == Sequence.Answer.DONE) done = true;
        return answer != Sequence.Answer.NONE;
    }

    @Override
    public void end() {
        devices.forEach(Device::remove);
        arena.blocks().restore();
    }

    @Override
    protected String state() {
        return sequence.status();
    }
}
