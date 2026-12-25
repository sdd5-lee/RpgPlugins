package org.rpg.rpgDungeon.look;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.rpg.rpgDungeon.boss.Zone;
import org.rpg.rpgDungeon.content.Boss;
import org.rpg.rpgDungeon.content.Move;
import org.rpg.rpgDungeon.content.Step;
import org.rpg.rpgDungeon.run.Services;
import org.rpg.rpgDungeon.run.Text;
import org.rpg.rpgMob.api.FloorMark;
import org.rpg.rpgMob.api.SpawnOptions;

import java.util.ArrayList;
import java.util.List;

/** 싸우지 않고 이펙트만 본다. 유저의 앞에 움직이지 않는 보스를 잠시 세우고, 있는 때를 차례로 보여 준다. */
public final class Preview {

    private static final double DISTANCE = 9;
    /** 유저를 노리는 공격을 보여 줄 자리까지의 거리. */
    private static final double TARGET_DISTANCE = 5;
    private static final double DEPTH = 30;
    private static final double BODY = 2.5;
    private static final int WARN_TICKS = 30;
    private static final int REPEATS = 5;
    private static final int PAUSE = 30;
    private static final int START = 20;

    /** 때리는 자리와, 예고한 뒤 때리기까지의 시간. */
    private record Shot(Zone zone, int ticks) {
    }

    private final Services services;
    private final Looks looks;
    private final String look;
    private final Player player;
    private final LivingEntity actor;
    private final Location stage;
    private int at = START;

    private Preview(Services services, Player player, String look) {
        this.services = services;
        this.looks = new Looks(services.mobs());
        this.look = look;
        this.player = player;
        this.stage = floor(player.getLocation().add(player.getLocation().getDirection().setY(0).normalize().multiply(DISTANCE)));
        // 옆모습이 보이게 세운다
        stage.setYaw(player.getLocation().getYaw() + 90);
        stage.setPitch(0);
        this.actor = spawn(user());
    }

    /** @throws IllegalArgumentException 없는 이펙트면 */
    public static void show(Services services, Player player, String look) {
        if (!new Looks(services.mobs()).names().contains(look)) throw new IllegalArgumentException("없는 이펙트입니다: " + look);
        new Preview(services, player, look).play();
    }

    // ==========================================
    // 세우기
    // ==========================================

    /** 날면서 내려다볼 때도 땅에 세운다. */
    private static Location floor(Location place) {
        RayTraceResult ground = place.getWorld().rayTraceBlocks(place, new Vector(0, -1, 0), DEPTH, FluidCollisionMode.NEVER, true);
        if (ground != null) place.setY(ground.getHitPosition().getY());
        return place;
    }

    /** 이 이펙트를 쓰는 보스. 없으면 null. */
    private Boss user() {
        return services.content().bosses().all().stream().filter(boss -> boss.looks().contains(look)).findFirst().orElse(null);
    }

    private LivingEntity spawn(Boss boss) {
        LivingEntity result = boss == null || !services.mobs().getMobIds().contains(boss.mob()) ? null
                : services.mobs().spawn(boss.mob(), stage, boss.level(), new SpawnOptions(1, false));
        if (result == null) result = stage.getWorld().spawn(stage, ArmorStand.class, stand -> stand.setInvisible(true));
        result.setAI(false);
        result.setInvulnerable(true);
        result.setPersistent(false);
        result.setRotation(stage.getYaw(), 0);
        return result;
    }

    // ==========================================
    // 보여 주기
    // ==========================================

    private void play() {
        for (Looks.Phase phase : looks.phases(look)) {
            switch (phase) {
                case WARN -> {
                } // 때리는 순간과 함께 보여 준다
                case HIT -> strike();
                default -> show(phase);
            }
        }
        later(at, actor::remove);
    }

    private void strike() {
        List<Shot> shots = shots();
        later(at, () -> {
            announce("예고하고 때리기");
            for (Shot shot : shots) {
                Telegraph telegraph = new Telegraph(looks, actor, look, shot.zone(), shot.ticks());
                later(shot.ticks(), telegraph::strike);
            }
        });
        at += shots.getLast().ticks() + PAUSE;
    }

    private void show(Looks.Phase phase) {
        Zone zone = phase == Looks.Phase.POOL ? shots().getFirst().zone() : Zone.circle(stage, BODY);
        int times = phase.every() > 0 ? REPEATS : 1;
        later(at, () -> {
            announce(phase.displayName());
            if (phase.floor() == null) return;
            FloorMark floor = looks.mark(phase, zone.area());
            later(times * phase.every(), floor::remove);
        });
        for (int i = 0; i < times; i++) later(at + i * phase.every(), () -> looks.play(actor, look, phase, zone.area().withTicks(phase.every())));
        at += times * phase.every() + PAUSE;
    }

    private void announce(String what) {
        if (player.isOnline()) Text.actionBar(player, "§e" + look + " §f" + what);
    }

    private void later(int ticks, Runnable action) {
        services.plugin().getServer().getScheduler().runTaskLater(services.plugin(), action, ticks);
    }

    /** 이 이펙트를 쓰는 패턴의 모양. 쓰는 패턴이 없으면 원 하나. */
    private List<Shot> shots() {
        for (Boss boss : services.content().bosses().all()) {
            for (Move move : boss.moves()) {
                if (!move.look().equals(look)) continue;
                for (Step step : move.steps()) {
                    if (step instanceof Step.Hit hit) return List.of(shot(hit));
                    if (step instanceof Step.Path path) return shots(path);
                }
            }
        }
        return List.of(new Shot(Zone.circle(stage, 5), WARN_TICKS));
    }

    private Shot shot(Step.Hit hit) {
        Location place = stage.clone();
        if (hit.aim() != Step.Aim.BOSS) place.add(stage.getDirection().multiply(TARGET_DISTANCE));
        if (hit.back()) place.setYaw(place.getYaw() + 180);
        return new Shot(Zone.of(hit, place), hit.strike().warn());
    }

    private List<Shot> shots(Step.Path path) {
        List<Shot> result = new ArrayList<>();
        for (int i = 1; i <= path.points(); i++) {
            Location place = stage.clone().add(stage.getDirection().multiply(path.length() / path.points() * i));
            result.add(new Shot(Zone.circle(place, path.strike().range()), path.strike().warn() + (i - 1) * Math.max(1, path.interval())));
        }
        return result;
    }
}
