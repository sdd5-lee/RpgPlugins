package org.rpg.rpgDungeon.boss;

import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.BarColor;
import org.bukkit.entity.LivingEntity;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Stage;

import java.util.ArrayList;
import java.util.List;

/** 보스보다 먼저 나오는 무리. 모두 쓰러뜨리면 다음 무리가 나온다. */
public final class WaveStage implements Stage {

    private static final double DISTANCE = 8;
    /** 다음 무리가 나오기까지. */
    private static final int BREAK_TICKS = 60;

    private final Run run;
    private final List<Dungeon.Wave> waves;
    private final List<LivingEntity> alive = new ArrayList<>();
    private int index;
    private int total;
    private int rest;

    public WaveStage(Run run, List<Dungeon.Wave> waves) {
        this.run = run;
        this.waves = waves;
    }

    @Override
    public boolean start() {
        run.bar().setColor(BarColor.RED);
        run.bar().setVisible(true);
        return spawn();
    }

    private boolean spawn() {
        Dungeon.Wave wave = waves.get(index);
        int next = 0;
        for (Location place : Ground.ring(run, run.center(), wave.count(), DISTANCE)) {
            String mob = wave.mobs().get(next++ % wave.mobs().size());
            LivingEntity entity = run.spawn(mob, place, wave.level(), run.settings().healthFor(run.players()));
            if (entity == null) return false;
            alive.add(entity);
        }
        total = alive.size();
        run.title("§c" + (index + 1) + "번째 무리", "§f" + total + "명", 30);
        return true;
    }

    @Override
    public boolean tick() {
        alive.removeIf(entity -> !entity.isValid());
        run.bar().setTitle("§c무리 " + (index + 1) + "/" + waves.size() + " §f남은 적 " + alive.size());
        run.bar().setProgress((double) alive.size() / total);
        if (!alive.isEmpty()) return false;
        if (index + 1 >= waves.size()) return true;
        if (++rest < BREAK_TICKS) return false;
        rest = 0;
        index++;
        if (!spawn()) run.fail("다음 무리가 나오지 못했습니다. 관리자에게 알려 주세요.");
        return false;
    }

    @Override
    public void stop() {
        alive.clear();
    }

    /** 관리자가 시험할 때: 0이면 지금 무리를 모두 쓰러뜨린다. */
    @Override
    public boolean setHealth(double percent) {
        for (LivingEntity entity : alive) {
            double max = entity.getAttribute(Attribute.MAX_HEALTH).getValue();
            entity.setHealth(Math.max(percent <= 0 ? 0 : 1, max * percent / 100));
        }
        return true;
    }
}
