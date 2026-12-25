package org.rpg.rpgDungeon.boss.gimmick;

import org.bukkit.Color;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Text;

/** 진행 중인 기믹 하나. 예고하고, 제한 시간 안에 해내는지 본다. */
public abstract class GimmickPlay {

    public enum Result { GOING, DONE, FAILED }

    protected static final Color READY = Color.fromRGB(255, 200, 40);
    protected static final Color FILLED = Color.fromRGB(80, 255, 80);
    /** 자리를 다시 그리는 간격. */
    protected static final int DRAW_TICKS = 5;

    protected final BossFight fight;
    protected final Run run;
    protected final Gimmick gimmick;
    private int warn;
    private int left;
    private final int total;

    protected GimmickPlay(BossFight fight, Gimmick gimmick, int time) {
        this.fight = fight;
        this.run = fight.run();
        this.gimmick = gimmick;
        this.warn = gimmick.warn();
        this.left = time;
        this.total = time;
    }

    public static GimmickPlay create(BossFight fight, Gimmick gimmick) {
        if (fight.run().standing().size() <= 1) return endure(fight, gimmick);
        return switch (gimmick.type()) {
            case STAND -> new StandPlay(fight, gimmick);
            case PRESS -> new PressPlay(fight, gimmick);
            case LURE -> new LurePlay(fight, gimmick);
            case CARRY -> new CarryPlay(fight, gimmick);
            case ORDER -> new OrderPlay(fight, gimmick);
            case RESCUE -> new RescuePlay(fight, gimmick);
        };
    }

    /** 혼자 남았을 때. 정한 시간을 버티면 해낸 것으로 한다. */
    public static GimmickPlay endure(BossFight fight, Gimmick gimmick) {
        return new EndurePlay(fight, gimmick);
    }

    public abstract void begin();

    /** 예고가 끝난 뒤 매 틱 부른다. */
    protected abstract Result play();

    /** 놓은 것과 붙잡은 사람을 되돌린다. */
    public abstract void end();

    /** 화면에 보일 진행 상황. 예: "자리 1/2" */
    protected abstract String state();

    /** 매 틱, 예고하는 동안에도 부른다. */
    protected void draw() {
    }

    /** 시간이 다 되었을 때. */
    protected Result timeOver() {
        return Result.FAILED;
    }

    /** 보여 주기만 하는 동안 제한 시간을 멈출지. */
    protected boolean isPaused() {
        return false;
    }

    public final Result tick() {
        draw();
        if (warn > 0) {
            warn--;
            return Result.GOING;
        }
        Result result = play();
        if (result != Result.GOING || isPaused()) return result;
        return --left <= 0 ? timeOver() : Result.GOING;
    }

    public boolean click(Player player, Block block) {
        return false;
    }

    public boolean touch(Player player, Entity entity) {
        return false;
    }

    public final Gimmick definition() {
        return gimmick;
    }

    public final String status() {
        return warn > 0 ? "곧 시작" : state() + " · " + Text.seconds(left) + "초";
    }

    public final double progress() {
        return Math.clamp((double) left / total, 0, 1);
    }

    public String help() {
        return gimmick.text();
    }

    public boolean isStill() {
        return gimmick.still();
    }

    public boolean isGuarded() {
        return gimmick.guard();
    }

    /** 혼자서는 할 수 없는지. */
    public boolean needsPartner() {
        return true;
    }

    protected final boolean isWarning() {
        return warn > 0;
    }

    /** 서 있는 사람 수로 정한 자리 수. */
    protected final int seats() {
        return run.settings().gimmicks().seats(run.standing().size(), gimmick.each());
    }

    /** 한 자리에 필요한 사람 수. 남은 사람이 모자라면 줄인다. */
    protected final int perSeat() {
        return Math.min(gimmick.each(), Math.max(1, run.standing().size()));
    }
}
