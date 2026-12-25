package org.rpg.rpgDungeon.run;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.api.PartyView;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.content.Room;
import org.rpg.rpgDungeon.room.Rooms;
import org.rpg.rpgDungeon.room.Slot;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** 들어갈 수 있는지 살피고, 자리가 없으면 줄을 세운다. */
public final class Entrance {

    private static final int SECOND = 20;

    /** 들어가려고 기다리는 파티. */
    private static final class Ticket {
        private final Dungeon dungeon;
        /** 혼자면 null. */
        private final UUID party;
        private final boolean puzzle;
        private final boolean test;
        private final List<UUID> players;
        /** 아직 자리가 없으면 null. */
        private Slot slot;
        private int left;

        private Ticket(Dungeon dungeon, UUID party, boolean puzzle, boolean test, List<UUID> players) {
            this.dungeon = dungeon;
            this.party = party;
            this.puzzle = puzzle;
            this.test = test;
            this.players = players;
        }

        private List<Player> online() {
            return players.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
        }

        private void tell(String message) {
            online().forEach(player -> player.sendMessage(Text.PREFIX + message));
        }
    }

    private final Services services;
    private final Runs runs;
    private final Rooms rooms;
    /** 먼저 온 순서. */
    private final List<Ticket> tickets = new ArrayList<>();

    public Entrance(Services services, Runs runs, Rooms rooms) {
        this.services = services;
        this.runs = runs;
        this.rooms = rooms;
    }

    // ==========================================
    // 들어가기
    // ==========================================

    /**
     * 파티장이 던전을 골랐다. 들어갈 수 없으면 이유를 알린다.
     *
     * @param alone 파티가 있어도 혼자 들어간다
     * @param test  인원, 조건, 입구를 보지 않는다
     */
    public void request(Player player, Dungeon dungeon, boolean puzzle, boolean alone, boolean test) {
        PartyView party = alone ? null : services.parties().getParty(player.getUniqueId()).orElse(null);
        List<Player> players = party == null ? List.of(player) : services.parties().getOnlineMembers(player);
        String problem = findProblem(player, party, players, dungeon, puzzle, test);
        if (problem != null) {
            player.sendMessage(Text.PREFIX + "§c" + problem);
            return;
        }
        Ticket ticket = new Ticket(dungeon, party == null ? null : party.id(), puzzle, test, players.stream().map(Player::getUniqueId).toList());
        tickets.add(ticket);
        prepare(ticket);
        if (ticket.slot == null) ticket.tell("열린 던전이 가득 차서 기다립니다. " + position(ticket) + "번째 순서입니다. 그만두려면 /던전 취소");
    }

    private String findProblem(Player player, PartyView party, List<Player> players, Dungeon dungeon, boolean puzzle, boolean test) {
        String broken = dungeon.problem(services.content());
        if (broken != null) return "아직 들어갈 수 없는 던전입니다." + (player.hasPermission("rpgdungeon.admin") ? " " + broken : "");
        if (puzzle && dungeon.puzzle() == null || !puzzle && !dungeon.hasBattle()) return "이 던전에는 그 방법이 없습니다.";
        if (party != null && !party.isLeader(player.getUniqueId())) return "파티장만 던전을 고를 수 있습니다.";
        if (party != null && party.isLocked()) return "지금은 들어갈 수 없습니다: " + party.lockReason();
        if (!test) {
            if (players.size() < dungeon.minPlayers()) return dungeon.minPlayers() + "명부터 들어갈 수 있습니다. (지금 " + players.size() + "명)";
            if (players.size() > dungeon.maxPlayers()) return dungeon.maxPlayers() + "명까지 들어갈 수 있습니다. (지금 " + players.size() + "명)";
        }
        for (Player member : players) {
            String problem = findProblem(member, dungeon, test);
            if (problem != null) return (member.equals(player) ? "" : member.getName() + "님: ") + problem;
        }
        return null;
    }

    private String findProblem(Player player, Dungeon dungeon, boolean test) {
        if (runs.of(player) != null) return "이미 던전에 들어가 있습니다.";
        if (find(player) != null) return "이미 들어갈 순서를 기다리고 있습니다.";
        return findPersonalProblem(player, dungeon, test);
    }

    private String findPersonalProblem(Player player, Dungeon dungeon, boolean test) {
        if (player.isDead()) return "쓰러져 있습니다.";
        if (services.core().isInCombat(player)) return "전투 중에는 들어갈 수 없습니다.";
        if (!services.stats().canTravel(player)) return "지금은 이동할 수 없습니다.";
        if (test) return null;
        List<String> unmet = dungeon.conditions().unmet(player);
        if (!unmet.isEmpty()) return "조건이 모자랍니다. " + String.join(", ", unmet);
        if (dungeon.gate() != null && !dungeon.gate().isNear(player.getLocation(), services.content().settings().gateRange())) {
            return "입구에서 멀리 있습니다. (입구 " + dungeon.gate().describe() + ")";
        }
        return null;
    }

    /** 파티가 먼저 들어가 있는 던전에 뒤따라 들어간다. */
    public void follow(Player player) {
        Run run = findFollowable(player);
        String problem = run == null ? "파티가 들어가 있는 던전이 없습니다." : findProblem(player, run.dungeon(), run.isTest());
        if (problem == null && run.state() != Run.State.WAITING) problem = "도전 중이라 지금은 들어갈 수 없습니다. 끝난 뒤에 다시 해 주세요.";
        if (problem == null && !run.isTest() && run.members().size() >= run.dungeon().maxPlayers()) problem = "자리가 없습니다.";
        if (problem != null) player.sendMessage(Text.PREFIX + "§c" + problem);
        else run.enter(player);
    }

    /** 파티가 들어가 있지만 자기는 없는 던전. 없으면 null. */
    public Run findFollowable(Player player) {
        PartyView party = services.parties().getParty(player.getUniqueId()).orElse(null);
        Run run = party == null ? null : runs.ofParty(party.id());
        return run != null && run.member(player) == null ? run : null;
    }

    // ==========================================
    // 기다리기
    // ==========================================

    private Ticket find(Player player) {
        return tickets.stream().filter(ticket -> ticket.players.contains(player.getUniqueId())).findFirst().orElse(null);
    }

    public boolean isWaiting(Player player) {
        return find(player) != null;
    }

    public void cancel(Player player) {
        Ticket ticket = find(player);
        if (ticket != null) cancel(ticket, player.getName() + "님이 취소해서 들어가지 않습니다.");
    }

    private void cancel(Ticket ticket, String reason) {
        ticket.tell("§c" + reason);
        tickets.remove(ticket);
        if (ticket.slot != null) rooms.release(ticket.slot);
    }

    public void cancelAll() {
        List.copyOf(tickets).forEach(ticket -> cancel(ticket, "던전을 닫는 중입니다."));
    }

    /** 자리를 기다리는 파티 중에서 몇 번째인지. */
    private int position(Ticket ticket) {
        return tickets.stream().filter(other -> other.slot == null).toList().indexOf(ticket) + 1;
    }

    /** 매 틱 부른다. */
    public void tick() {
        for (Ticket ticket : List.copyOf(tickets)) {
            if (ticket.slot == null) {
                if (position(ticket) == 1 && prepare(ticket)) announceQueue();
                continue;
            }
            if (ticket.left > 0) {
                if (ticket.left % SECOND == 0) countDown(ticket);
                ticket.left--;
            } else if (ticket.slot.ready()) {
                enter(ticket);
            }
        }
    }

    /** 자리를 잡고 방을 짓기 시작한다. */
    private boolean prepare(Ticket ticket) {
        if (position(ticket) > 1) return false;
        String broken = ticket.dungeon.problem(services.content());
        if (broken != null) {
            cancel(ticket, "던전이 바뀌어 들어갈 수 없습니다.");
            return false;
        }
        Room room = services.content().rooms().get(ticket.dungeon.room());
        ticket.slot = rooms.acquire(room, services.content().settings().maxOpen());
        if (ticket.slot == null) return false;
        ticket.left = services.content().settings().enterTime();
        ticket.tell("§d" + ticket.dungeon.name() + "§f에 " + Text.time(ticket.left) + " 뒤에 들어갑니다. 그만두려면 /던전 취소");
        if (!ticket.slot.room().equals(room)) {
            ticket.online().stream().filter(player -> player.hasPermission("rpgdungeon.admin"))
                    .forEach(player -> player.sendMessage(Text.PREFIX + "§7맵에서 방을 찾지 못해 둥근 돌 방을 씁니다. /던전관리 확인"));
        }
        return true;
    }

    private void announceQueue() {
        for (Ticket ticket : tickets) if (ticket.slot == null) ticket.tell("이제 " + position(ticket) + "번째 순서입니다.");
    }

    private static void countDown(Ticket ticket) {
        for (Player player : ticket.online()) {
            Text.actionBar(player, "§d" + ticket.dungeon.name() + " §f입장까지 " + ticket.left / SECOND);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1);
        }
    }

    private void enter(Ticket ticket) {
        String problem = findEntryProblem(ticket);
        if (problem != null) {
            cancel(ticket, problem);
            return;
        }
        tickets.remove(ticket);
        runs.open(ticket.dungeon, ticket.slot, ticket.party, ticket.puzzle, ticket.test, ticket.online());
    }

    /** 기다리는 동안 달라진 것이 없는지 다시 본다. */
    private String findEntryProblem(Ticket ticket) {
        List<Player> players = ticket.online();
        if (players.size() < ticket.players.size()) return "접속을 끊은 사람이 있어 들어가지 않습니다.";
        for (Player player : players) {
            UUID party = services.parties().getParty(player.getUniqueId()).map(PartyView::id).orElse(null);
            if (ticket.party != null && !ticket.party.equals(party)) return "파티가 바뀌어 들어가지 않습니다.";
            String problem = findPersonalProblem(player, ticket.dungeon, ticket.test);
            if (problem != null) return player.getName() + "님: " + problem;
        }
        return null;
    }
}
