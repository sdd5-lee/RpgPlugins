package org.rpg.rpgDungeon.boss.gimmick;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.boss.Zone;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.run.Member;
import org.rpg.rpgDungeon.run.Text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 구하기. 붙잡힌 사람 옆에서 웅크리고 있으면 풀려난다. */
final class RescuePlay extends GimmickPlay {

    /** 붙잡힌 사람과, 풀려나기까지 지난 시간. */
    private final Map<Member, Integer> captives = new HashMap<>();
    private int time;

    RescuePlay(BossFight fight, Gimmick gimmick) {
        super(fight, gimmick, gimmick.time());
    }

    @Override
    public void begin() {
        List<Player> players = new ArrayList<>(run.standing());
        Collections.shuffle(players);
        int count = Math.clamp(players.size() / gimmick.per(), 1, players.size() - 1);
        for (Player player : players.subList(0, count)) {
            Member member = run.member(player);
            member.setHeld(true);
            captives.put(member, 0);
            player.sendTitle("§c붙잡혔습니다", "§f동료가 옆에서 웅크리면 풀려납니다", 5, 60, 10);
        }
    }

    @Override
    protected void draw() {
        if (time++ % DRAW_TICKS != 0) return;
        for (Member captive : captives.keySet()) {
            Player player = captive.player();
            if (player == null) continue;
            Location place = player.getLocation();
            place.getWorld().spawnParticle(Particle.WITCH, place.clone().add(0, 1, 0), 6, 0.4, 0.7, 0.4);
            Zone.circle(place, gimmick.range()).draw(READY, 1);
        }
    }

    @Override
    protected Result play() {
        for (Member captive : List.copyOf(captives.keySet())) {
            if (!captive.standing() || run.member(captive.id()) == null) {
                release(captive); // 접속을 끊었거나 쓰러졌다
                continue;
            }
            Player player = captive.player();
            Player helper = run.standing().stream().filter(other -> other.isSneaking() && run.member(other).canMove()
                    && other.getLocation().distanceSquared(player.getLocation()) <= gimmick.range() * gimmick.range()).findFirst().orElse(null);
            int progress = helper == null ? Math.max(0, captives.get(captive) - 1) : captives.get(captive) + 1;
            captives.put(captive, progress);
            if (helper != null) Text.actionBar(helper, "§a풀어 주는 중 " + progress * 100 / Math.max(1, gimmick.hold()) + "%");
            if (progress >= gimmick.hold()) {
                release(captive);
                player.playSound(player.getLocation(), Sound.BLOCK_CHAIN_BREAK, 1, 1);
                run.broadcast("§a" + captive.name() + "님이 풀려났습니다.");
            }
        }
        return captives.isEmpty() ? Result.DONE : Result.GOING;
    }

    private void release(Member captive) {
        captive.setHeld(false);
        captives.remove(captive);
    }

    @Override
    public void end() {
        List.copyOf(captives.keySet()).forEach(this::release);
    }

    @Override
    protected String state() {
        return "붙잡힌 사람 " + captives.size() + "명";
    }

    @Override
    public String help() {
        return "§c" + captives.keySet().stream().map(Member::name).collect(Collectors.joining(", ")) + "§f. " + super.help();
    }
}
