package org.rpg.rpgDungeon.run;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.api.PartyChangeEvent;
import org.farmPlugin.teamPlugin.api.PartyView;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.reward.RewardService;
import org.rpg.rpgDungeon.room.Rooms;
import org.rpg.rpgDungeon.room.Slot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/** 열려 있는 던전들. */
public final class Runs {

    private final Services services;
    private final RewardService rewards;
    private final Rooms rooms;
    private final Passage passage;
    private final List<Run> open = new ArrayList<>();
    private int nextNumber = 1;

    public Runs(Services services, RewardService rewards, Rooms rooms, Passage passage) {
        this.services = services;
        this.rewards = rewards;
        this.rooms = rooms;
        this.passage = passage;
    }

    // ==========================================
    // 조회
    // ==========================================

    public List<Run> all() {
        return Collections.unmodifiableList(open);
    }

    /** 던전에 들어가 있지 않으면 null. */
    public Run of(Player player) {
        return of(player.getUniqueId());
    }

    private Run of(UUID player) {
        return open.stream().filter(run -> run.member(player) != null).findFirst().orElse(null);
    }

    /** 이 엔티티가 던전의 몬스터일 때 그 던전. 아니면 null. */
    public Run ofMob(Entity entity) {
        return open.stream().filter(run -> run.isMob(entity)).findFirst().orElse(null);
    }

    /** 이 파티가 들어가 있는 던전. 없으면 null. */
    public Run ofParty(UUID party) {
        return open.stream().filter(run -> party.equals(run.party())).findFirst().orElse(null);
    }

    public boolean isDungeonWorld(Location location) {
        return rooms.world().equals(location.getWorld());
    }

    // ==========================================
    // 열고 닫기
    // ==========================================

    void open(Dungeon dungeon, Slot slot, UUID party, boolean puzzle, boolean test, List<Player> players) {
        Run run = new Run(services, rewards, passage, nextNumber++, dungeon, slot, party, puzzle, test);
        open.add(run);
        players.forEach(run::enter);
    }

    /** 스스로 나간다. 파티장이 나가면 모두 함께 나간다. */
    public void leave(Player player) {
        Run run = of(player);
        if (run.members().size() > 1 && isPartyLeader(run, player)) {
            run.broadcast("파티장 " + player.getName() + "님이 나가서 모두 함께 나갑니다.");
            run.close();
        } else {
            run.leave(player);
        }
        sweep();
    }

    private boolean isPartyLeader(Run run, Player player) {
        return run.party() != null && services.parties().getPartyById(run.party()).map(party -> party.isLeader(player.getUniqueId())).orElse(false);
    }

    public void close(Run run) {
        run.broadcast("관리자가 던전을 닫았습니다.");
        run.close();
        sweep();
    }

    public void closeAll() {
        List.copyOf(open).forEach(Run::close);
        sweep();
    }

    /** 닫힌 던전의 공간을 돌려준다. */
    private void sweep() {
        for (Run run : List.copyOf(open)) {
            if (!run.isClosed()) continue;
            open.remove(run);
            rooms.release(run.slot());
        }
    }

    /** 매 틱 부른다. */
    public void tick() {
        for (Run run : List.copyOf(open)) {
            try {
                run.tick();
            } catch (RuntimeException e) {
                // 던전 하나의 문제로 다른 던전까지 멈추지 않게 한다
                services.plugin().getLogger().log(Level.SEVERE, "던전 " + run.dungeon().id() + "에서 문제가 생겨 닫습니다.", e);
                run.broadcast("§c문제가 생겨 던전을 닫습니다. 관리자에게 알려 주세요.");
                run.close();
            }
        }
        sweep();
    }

    // ==========================================
    // 유저가 드나들 때
    // ==========================================

    public void joined(Player player) {
        Run run = of(player);
        if (run != null) run.rejoin(player);
        else if (passage.isInside(player) || isDungeonWorld(player.getLocation())) passage.leave(player); // 그사이 닫혔거나 서버가 갑자기 꺼졌다
        rewards.settleOwed(player);
    }

    public void quit(Player player) {
        Run run = of(player);
        if (run != null) run.quit(player);
    }

    /** 다른 곳으로 옮겨진 뒤에 부른다. 우리가 옮긴 것이면 아무 일도 하지 않는다. */
    public void moved(Player player, Location destination) {
        if (passage.moving()) return;
        Run run = of(player);
        if (run == null || isDungeonWorld(destination)) return;
        run.movedAway(player);
        sweep();
    }

    public void respawned(Player player) {
        Run run = of(player);
        if (run != null) run.respawned(player);
    }

    public void partyChanged(PartyChangeEvent event) {
        PartyView party = event.getParty();
        switch (event.getReason()) {
            case LEFT, KICKED, EXPIRED -> {
                Run run = ofParty(party.id());
                if (run != null) remove(run, event.getPlayer());
            }
            case DISBANDED -> {
                Run run = ofParty(party.id());
                if (run == null) return;
                if (run.members().size() == 1) {
                    run.becomeSolo();
                } else {
                    run.broadcast("파티가 해체되어 던전을 닫습니다.");
                    run.close();
                }
            }
            default -> {
            }
        }
        sweep();
    }

    private static void remove(Run run, UUID id) {
        Member member = run.member(id);
        if (member == null) return;
        Player player = member.player();
        if (player != null) run.leave(player);
        else run.expire(id);
    }
}
