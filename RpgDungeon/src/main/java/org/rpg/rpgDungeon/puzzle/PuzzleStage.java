package org.rpg.rpgDungeon.puzzle;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.BarColor;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.boss.Ground;
import org.rpg.rpgDungeon.content.Puzzle;
import org.rpg.rpgDungeon.run.Device;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Stage;
import org.rpg.rpgStat.api.DamageRequest;

import java.util.List;

/** 싸우는 대신 푸는 퍼즐. 틀리면 피해를 받는다. */
public abstract class PuzzleStage implements Stage {

    private static final int BAR_TICKS = 5;

    protected final Run run;
    protected final Puzzle puzzle;
    protected int time;
    private boolean solved;

    protected PuzzleStage(Run run, Puzzle puzzle) {
        this.run = run;
        this.puzzle = puzzle;
    }

    public static PuzzleStage create(Run run, Puzzle puzzle) {
        return switch (puzzle.type()) {
            case ORDER -> new OrderPuzzle(run, puzzle);
            case TURN -> new TurnPuzzle(run, puzzle);
            case QUIZ -> new QuizPuzzle(run, puzzle);
            case FIND -> new FindPuzzle(run, puzzle);
            case PATH -> new PathPuzzle(run, puzzle);
        };
    }

    protected abstract void begin();

    /** 매 틱 부른다. */
    protected abstract void play();

    /** 0에서 1까지. */
    protected abstract double progress();

    /** 화면에 보일 진행 상황. 예: "2/3단계" */
    protected abstract String state();

    @Override
    public final boolean start() {
        begin();
        run.bar().setColor(BarColor.BLUE);
        run.bar().setVisible(true);
        run.title("§b" + puzzle.type().displayName(), "§f" + puzzle.text(), 60);
        run.broadcast("§b" + puzzle.text());
        return true;
    }

    @Override
    public final boolean tick() {
        time++;
        play();
        if (time % BAR_TICKS == 0) {
            run.bar().setTitle("§b" + puzzle.type().displayName() + " §f" + state());
            run.bar().setProgress(Math.clamp(progress(), 0, 1));
        }
        return solved;
    }

    protected final void solve() {
        solved = true;
    }

    protected final List<Device> placeDevices(int count) {
        List<Location> named = run.spots(puzzle.spots());
        // 이름을 정해 둔 자리는 적힌 차례대로 모두 쓴다
        List<Location> places = named.isEmpty() ? Ground.ring(run, run.center(), count, puzzle.distance()) : named;
        return places.stream().map(place -> Device.place(run, place, puzzle.block())).toList();
    }

    protected final void wrong(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f, 1.4f);
        double damage = player.getAttribute(Attribute.MAX_HEALTH).getValue() * puzzle.percent() / 100;
        if (damage > 0) run.services().stats().dealDamage(null, player, DamageRequest.fixed(damage));
    }

    protected final void cheer(String message) {
        run.broadcast("§a" + message);
        run.online().forEach(player -> player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f));
    }

    @Override
    public String striking() {
        return puzzle.type().displayName() + " 퍼즐";
    }

    /** 관리자가 시험할 때 바로 푼다. */
    @Override
    public boolean finishGimmick(boolean success) {
        if (success) solve();
        return success;
    }
}
