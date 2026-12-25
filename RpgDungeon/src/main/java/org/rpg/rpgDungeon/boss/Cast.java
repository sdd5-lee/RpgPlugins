package org.rpg.rpgDungeon.boss;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.rpg.rpgDungeon.content.Move;
import org.rpg.rpgDungeon.content.Step;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** 보스가 쓰고 있는 패턴 하나. 동작을 차례로 한다. */
final class Cast {

    private static final int DRAW_TICKS = 4;
    private static final Color WARN = Color.fromRGB(255, 60, 40);

    /** 진행 중인 동작. 끝났으면 true. */
    private interface Act {
        boolean tick();

        /** 끝나기 전에 멈췄을 때 되돌릴 것. */
        default void stop() {
        }
    }

    private final BossFight fight;
    private final Move move;
    private final Iterator<Step> steps;
    private Act current;
    /** 보스가 제자리에 서서 쓰는 동작인지. */
    private boolean rooted;

    Cast(BossFight fight, Move move) {
        this.fight = fight;
        this.move = move;
        this.steps = move.steps().iterator();
    }

    boolean rooted() {
        return rooted;
    }

    /** 다 썼으면 true. */
    boolean tick() {
        while (current == null || current.tick()) {
            if (!steps.hasNext()) {
                current = null;
                rooted = false;
                return true;
            }
            current = begin(steps.next());
        }
        return false;
    }

    void stop() {
        if (current != null) current.stop();
    }

    private Act begin(Step step) {
        rooted = false;
        return switch (step) {
            case Step.Hit hit -> hit(hit);
            case Step.Path path -> path(path);
            case Step.Summon summon -> {
                fight.summon(summon);
                yield () -> true;
            }
            case Step.Husk husk -> {
                fight.leaveHusk(husk);
                yield () -> true;
            }
            case Step.Buff buff -> {
                if (buff.self()) fight.apply(buff.effect(), fight.entity());
                else fight.run().standing().forEach(player -> fight.apply(buff.effect(), player));
                yield () -> true;
            }
        };
    }

    // ==========================================
    // 때리기
    // ==========================================

    private Act hit(Step.Hit hit) {
        List<Zone> zones = zonesOf(hit);
        rooted = hit.aim() == Step.Aim.BOSS;
        LivingEntity boss = fight.entity();
        boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_EVOKER_PREPARE_ATTACK, 0.7f, 1.3f);
        return new Act() {
            private int time;

            @Override
            public boolean tick() {
                if (time < hit.strike().warn()) {
                    if (time % DRAW_TICKS == 0) for (Zone zone : zones) zone.draw(WARN, (double) time / hit.strike().warn());
                    time++;
                    return false;
                }
                if (rooted) boss.swingMainHand();
                strike(zones, hit.strike());
                return true;
            }
        };
    }

    private List<Zone> zonesOf(Step.Hit hit) {
        LivingEntity boss = fight.entity();
        Player target = fight.target();
        return switch (hit.aim()) {
            case BOSS -> {
                float yaw = target == null ? boss.getLocation().getYaw() : yawTo(boss.getLocation(), target.getLocation());
                boss.setRotation(yaw, 0);
                yield List.of(zone(hit, boss.getLocation(), hit.back() ? yaw + 180 : yaw));
            }
            case TARGET -> target == null ? List.of() : List.of(zoneToward(hit, target));
            case RANDOM -> {
                List<Player> players = new ArrayList<>(fight.run().standing());
                Collections.shuffle(players);
                List<Zone> result = new ArrayList<>();
                for (int i = 0; i < hit.count() && !players.isEmpty(); i++) {
                    Player player = players.get(i % players.size());
                    Zone zone = zoneToward(hit, player);
                    // 사람보다 자리가 많으면 둘레에 흩어 놓는다
                    if (i >= players.size()) zone = moved(zone, i);
                    result.add(zone);
                }
                yield result;
            }
        };
    }

    /** 원은 유저의 발밑에, 부채꼴과 직선은 보스에게서 유저 쪽으로. */
    private Zone zoneToward(Step.Hit hit, Player player) {
        Location boss = fight.entity().getLocation();
        if (hit.shape() == Step.Shape.CIRCLE) return zone(hit, Ground.findOr(fight.run(), player.getLocation(), player.getLocation()), 0);
        return zone(hit, boss, yawTo(boss, player.getLocation()));
    }

    private Zone moved(Zone zone, int index) {
        double angle = index * 2.4; // 겹치지 않게 돌아가며
        Location spot = zone.origin().clone().add(Math.cos(angle) * zone.range() * 2, 0, Math.sin(angle) * zone.range() * 2);
        return new Zone(zone.shape(), Ground.findOr(fight.run(), spot, zone.origin()), zone.yaw(), zone.range(), zone.angle(), zone.width());
    }

    private static Zone zone(Step.Hit hit, Location origin, float yaw) {
        return new Zone(hit.shape(), origin, yaw, hit.strike().range(), hit.angle(), hit.width());
    }

    private static float yawTo(Location from, Location to) {
        return (float) Math.toDegrees(Math.atan2(from.getX() - to.getX(), to.getZ() - from.getZ()));
    }

    private void strike(List<Zone> zones, Step.Strike strike) {
        for (Zone zone : zones) {
            Location center = zone.origin().clone().add(0, 0.5, 0);
            center.getWorld().spawnParticle(Particle.EXPLOSION, center, 2, 0.8, 0.2, 0.8);
            center.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.2f);
            if (strike.pool() != null) fight.addPool(new Pool(fight, zone, strike, move.name()));
        }
        for (Player player : fight.run().standing()) {
            // 자리가 겹쳐도 한 번만 맞는다
            if (zones.stream().noneMatch(zone -> zone.contains(player.getLocation()))) continue;
            if (fight.hurt(player, strike.percent(), strike.kind(), move.name(), true)) fight.apply(strike.effect(), player);
        }
    }

    // ==========================================
    // 길을 따라 터지기
    // ==========================================

    private Act path(Step.Path path) {
        List<Zone> zones = zonesOf(path);
        rooted = true;
        Act act = new Act() {
            private int time;
            private int next;

            @Override
            public boolean tick() {
                int since = time++ - path.strike().warn();
                if (since < 0) {
                    if ((time - 1) % DRAW_TICKS == 0) for (Zone zone : zones) zone.draw(WARN, (double) time / path.strike().warn());
                    return false;
                }
                if (since % Math.max(1, path.interval()) != 0) return false;
                Zone zone = zones.get(next++);
                strike(List.of(zone), path.strike());
                if (next < zones.size()) return false;
                stop();
                fight.entity().teleport(zone.origin());
                return true;
            }

            @Override
            public void stop() {
                if (path.hide()) fight.setHidden(false);
            }
        };
        if (path.hide()) fight.setHidden(true);
        return act;
    }

    /** 벽을 만나면 거기서 끝난다. */
    private List<Zone> zonesOf(Step.Path path) {
        Location from = fight.entity().getLocation();
        Player target = fight.target();
        Vector direction = target == null ? from.getDirection() : target.getLocation().toVector().subtract(from.toVector());
        direction.setY(0);
        direction = direction.lengthSquared() < 0.01 ? new Vector(0, 0, 1) : direction.normalize();
        List<Zone> result = new ArrayList<>();
        Location last = from;
        for (int i = 1; i <= path.points(); i++) {
            Location spot = Ground.find(fight.run(), last.clone().add(direction.clone().multiply(path.length() / path.points())));
            if (spot == null) break;
            result.add(Zone.circle(spot, path.strike().range()));
            last = spot;
        }
        if (result.isEmpty()) result.add(Zone.circle(from, path.strike().range()));
        return result;
    }
}
