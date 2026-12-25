package org.rpg.rpgDungeon.puzzle;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.content.Puzzle;
import org.rpg.rpgDungeon.run.Device;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Sequence;

import java.util.List;

/** 빛난 순서대로 누르기. 단계마다 외울 것이 늘어난다. */
final class OrderPuzzle extends PuzzleStage {

    private List<Device> devices = List.of();
    private Sequence sequence;
    private int round;

    OrderPuzzle(Run run, Puzzle puzzle) {
        super(run, puzzle);
    }

    @Override
    protected void begin() {
        devices = placeDevices(puzzle.count());
        sequence = new Sequence(devices);
        sequence.restart(puzzle.rounds().getFirst());
    }

    @Override
    protected void play() {
        sequence.tick();
    }

    @Override
    public boolean click(Player player, Block block) {
        Sequence.Answer answer = sequence.press(block);
        switch (answer) {
            case WRONG -> {
                wrong(player);
                sequence.restart(puzzle.rounds().get(round));
            }
            case DONE -> next();
            default -> {
            }
        }
        return answer != Sequence.Answer.NONE;
    }

    private void next() {
        if (++round >= puzzle.rounds().size()) {
            solve();
            return;
        }
        cheer(round + "단계를 맞혔습니다.");
        sequence.restart(puzzle.rounds().get(round));
    }

    @Override
    protected double progress() {
        return (double) round / puzzle.rounds().size();
    }

    @Override
    protected String state() {
        return Math.min(round + 1, puzzle.rounds().size()) + "/" + puzzle.rounds().size() + "단계 · " + sequence.status();
    }

    @Override
    public void stop() {
        devices.forEach(Device::remove);
    }
}
