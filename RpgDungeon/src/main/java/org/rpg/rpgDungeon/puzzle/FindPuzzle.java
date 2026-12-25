package org.rpg.rpgDungeon.puzzle;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.content.Puzzle;
import org.rpg.rpgDungeon.run.Device;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Text;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 진짜 찾기. 가까이 갈수록 따뜻해진다. 찾을 때마다 자리가 바뀐다. */
final class FindPuzzle extends PuzzleStage {

    private static final int HINT_TICKS = 10;
    private static final double HOT = 3;
    private static final double WARM = 7;
    private static final double COOL = 12;

    private List<Device> devices = List.of();
    private Device real;
    private int found;

    FindPuzzle(Run run, Puzzle puzzle) {
        super(run, puzzle);
    }

    @Override
    protected void begin() {
        devices = placeDevices(puzzle.count());
        hide();
    }

    private void hide() {
        Device before = real;
        List<Device> others = devices.stream().filter(device -> device != before).toList();
        List<Device> choices = others.isEmpty() ? devices : others;
        real = choices.get(ThreadLocalRandom.current().nextInt(choices.size()));
    }

    @Override
    protected void play() {
        if (time % HINT_TICKS == 0) run.standing().forEach(player -> Text.actionBar(player, hint(player.getLocation().distance(real.center()))));
    }

    private static String hint(double distance) {
        if (distance <= HOT) return "§c뜨겁다";
        if (distance <= WARM) return "§6따뜻하다";
        return distance <= COOL ? "§e미지근하다" : "§b차갑다";
    }

    @Override
    public boolean click(Player player, Block block) {
        Device device = devices.stream().filter(one -> one.is(block)).findFirst().orElse(null);
        if (device == null) return false;
        if (device != real) {
            wrong(player);
        } else if (++found >= puzzle.need()) {
            solve();
            return true;
        } else {
            cheer("진짜를 찾았습니다. 앞으로 " + (puzzle.need() - found) + "번");
        }
        hide();
        return true;
    }

    @Override
    protected double progress() {
        return (double) found / puzzle.need();
    }

    @Override
    protected String state() {
        return found + "/" + puzzle.need();
    }

    @Override
    public void stop() {
        devices.forEach(Device::remove);
    }
}
