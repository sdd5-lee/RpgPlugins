package org.rpg.rpgDungeon.puzzle;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.rpg.rpgDungeon.content.Puzzle;
import org.rpg.rpgDungeon.run.Run;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 발판 기억하기. 빛난 발판만 밟고 건너편까지 간다. 발판 하나는 2x2블록이다.
 * 한 명이라도 건너면 끝난다.
 */
final class PathPuzzle extends PuzzleStage {

    private static final int TILE = 2;
    private static final int SHOW_TICKS = 80;
    /** 발판을 밟은 것으로 보는 높이. */
    private static final double HEIGHT = 1.5;

    /** 첫 줄 가운데의 바닥 블록. */
    private Block origin;
    /** 건너가는 방향과 그 오른쪽. */
    private int forwardX;
    private int forwardZ;
    /** 줄마다 안전한 발판. */
    private int[] safe = {};
    private int showing;
    /** 유저마다 차례대로 밟은 줄의 수. */
    private final Map<UUID, Integer> rows = new HashMap<>();

    PathPuzzle(Run run, Puzzle puzzle) {
        super(run, puzzle);
    }

    @Override
    protected void begin() {
        Location center = run.center();
        Vector toCenter = center.toVector().subtract(run.home().toVector());
        boolean alongX = Math.abs(toCenter.getX()) > Math.abs(toCenter.getZ());
        forwardX = alongX ? (int) Math.signum(toCenter.getX()) : 0;
        forwardZ = alongX ? 0 : toCenter.getZ() > 0 ? 1 : -1;
        List<Location> spots = run.spots(puzzle.spots());
        // 자리를 정하지 않았으면 발판의 한가운데가 방의 가운데에 오게 한다
        Location first = spots.isEmpty() ? center.add(-forwardX * puzzle.length(), 0, -forwardZ * puzzle.length()) : spots.getFirst();
        origin = first.getBlock().getRelative(0, -1, 0);
        safe = new int[puzzle.length()];
        reveal();
    }

    /** 길을 새로 정하고 잠시 보여 준다. 이어진 줄의 발판은 서로 붙어 있다. */
    private void reveal() {
        safe[0] = ThreadLocalRandom.current().nextInt(puzzle.width());
        for (int row = 1; row < safe.length; row++) {
            safe[row] = Math.clamp(safe[row - 1] + ThreadLocalRandom.current().nextInt(-1, 2), 0, puzzle.width() - 1);
        }
        rows.clear();
        showing = SHOW_TICKS;
        paint();
    }

    private void paint() {
        Material plain = puzzle.block() != null ? puzzle.block() : Material.LIGHT_GRAY_CONCRETE;
        for (int row = 0; row < puzzle.length(); row++) {
            for (int column = 0; column < puzzle.width(); column++) {
                Material material = showing > 0 && column == safe[row] ? Material.SEA_LANTERN : (row + column) % 2 == 0 ? plain : Material.GRAY_CONCRETE;
                for (int i = 0; i < TILE * TILE; i++) run.blocks().set(tile(row, column, i / TILE, i % TILE), material);
            }
        }
    }

    private Block tile(int row, int column, int along, int across) {
        int forward = row * TILE + along;
        int side = column * TILE + across - puzzle.width(); // 가운데가 한가운데 오게
        return origin.getRelative(forwardX * forward - forwardZ * side, 0, forwardZ * forward + forwardX * side);
    }

    @Override
    protected void play() {
        if (showing > 0 && --showing == 0) paint();
        for (Player player : run.standing()) step(player);
    }

    private void step(Player player) {
        Location location = player.getLocation();
        double height = location.getY() - origin.getY() - 1;
        if (height < -0.5 || height > HEIGHT) return;
        int dx = location.getBlockX() - origin.getX();
        int dz = location.getBlockZ() - origin.getZ();
        int row = Math.floorDiv(dx * forwardX + dz * forwardZ, TILE);
        int column = Math.floorDiv(dz * forwardX - dx * forwardZ + puzzle.width(), TILE);
        if (row < 0 || row >= puzzle.length() || column < 0 || column >= puzzle.width()) return;
        if (column != safe[row] || showing > 0) {
            // 보여 주는 동안에는 밟을 수 없다
            player.teleport(run.home());
            rows.remove(player.getUniqueId());
            if (showing > 0) return;
            run.broadcast("§c" + player.getName() + "님이 잘못 밟았습니다. 길이 바뀝니다.");
            wrong(player);
            reveal();
            return;
        }
        int done = rows.getOrDefault(player.getUniqueId(), 0);
        if (row != done) return; // 옆에서 끼어들거나 건너뛰면 세지 않는다
        rows.put(player.getUniqueId(), done + 1);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 0.7f + (float) done / puzzle.length());
        if (done + 1 >= puzzle.length()) solve();
    }

    @Override
    protected double progress() {
        return (double) best() / puzzle.length();
    }

    private int best() {
        return rows.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    @Override
    protected String state() {
        return showing > 0 ? "길을 외우세요" : best() + "/" + puzzle.length() + "줄";
    }

    @Override
    public void stop() {
    }
}
