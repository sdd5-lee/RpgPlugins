package org.rpg.rpgDungeon.puzzle;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.content.Puzzle;
import org.rpg.rpgDungeon.run.Device;
import org.rpg.rpgDungeon.run.Run;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 돌려 맞추기. 거울, 물길, 풍향계처럼 돌리는 장치. 하나를 돌리면 다음 것도 함께 돌아간다. */
final class TurnPuzzle extends PuzzleStage {

    private static final String[] ARROWS = {"↑", "→", "↓", "←"};

    private List<Device> devices = List.of();
    /** 0이면 맞춘 것이다. */
    private int[] turns = {};

    TurnPuzzle(Run run, Puzzle puzzle) {
        super(run, puzzle);
    }

    @Override
    protected void begin() {
        devices = placeDevices(puzzle.count());
        turns = new int[devices.size()];
        // 거꾸로 돌려서 섞으므로 언제나 풀 수 있다
        while (matched() == turns.length) {
            for (int i = 0; i < turns.length; i++) turn(i, ThreadLocalRandom.current().nextInt(ARROWS.length));
        }
        show();
    }

    private void turn(int index, int times) {
        turns[index] = (turns[index] + times) % ARROWS.length;
        if (index + 1 < turns.length) turns[index + 1] = (turns[index + 1] + times) % ARROWS.length;
    }

    private int matched() {
        return (int) Arrays.stream(turns).filter(turn -> turn == 0).count();
    }

    private void show() {
        for (int i = 0; i < turns.length; i++) {
            Device device = devices.get(i);
            boolean right = turns[i] == 0;
            device.label((right ? "§a" : "§e") + ARROWS[turns[i]]);
            if (right && !device.isLit()) device.light(Material.EMERALD_BLOCK, Color.LIME);
            if (!right) device.dark();
        }
    }

    @Override
    protected void play() {
    }

    @Override
    public boolean click(Player player, Block block) {
        for (int i = 0; i < turns.length; i++) {
            if (!devices.get(i).is(block)) continue;
            turn(i, 1);
            devices.get(i).sound(Sound.BLOCK_GRINDSTONE_USE, 1.4f);
            show();
            if (matched() == turns.length) solve();
            return true;
        }
        return false;
    }

    @Override
    protected double progress() {
        return (double) matched() / turns.length;
    }

    @Override
    protected String state() {
        return matched() + "/" + turns.length;
    }

    @Override
    public void stop() {
        devices.forEach(Device::remove);
    }
}
