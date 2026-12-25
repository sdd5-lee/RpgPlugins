package org.farmPlugin.teamPlugin.sidebar;

import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.farmPlugin.teamPlugin.api.PartyView;
import org.farmPlugin.teamPlugin.party.PartyService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 화면 오른쪽의 파티 점수판. 유저마다 점수판을 하나씩 만들고 바뀐 줄만 고친다. */
public final class PartySidebar {

    private static final int MIN_MEMBERS = 2;

    private static final class Board {
        private final Scoreboard scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        private final Objective objective = scoreboard.registerNewObjective("party", Criteria.DUMMY, "파티");
        private final List<String> lines = new ArrayList<>();
        private String title = "";

        private Board() {
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        }

        private void show(String newTitle, List<String> newLines) {
            if (!title.equals(newTitle)) {
                objective.setDisplayName(newTitle);
                title = newTitle;
            }
            if (lines.size() != newLines.size()) {
                // 줄 순서는 점수로 정하므로 줄 수가 바뀌면 점수를 다시 매긴다
                for (int i = newLines.size(); i < lines.size(); i++) scoreboard.resetScores(entry(i));
                for (int i = 0; i < newLines.size(); i++) objective.getScore(entry(i)).setScore(newLines.size() - i);
            }
            for (int i = 0; i < newLines.size(); i++) {
                if (i < lines.size() && lines.get(i).equals(newLines.get(i))) continue;
                Team line = scoreboard.getTeam("line" + i);
                if (line == null) {
                    line = scoreboard.registerNewTeam("line" + i);
                    line.addEntry(entry(i));
                }
                line.setPrefix(newLines.get(i));
            }
            lines.clear();
            lines.addAll(newLines);
        }

        /** 보이지 않는 줄 이름. 글자는 앞에 붙는 prefix로 보여 준다. */
        private static String entry(int index) {
            return "§" + Integer.toHexString(index) + "§r";
        }
    }

    private final PartyService service;
    private boolean enabled;
    private final Map<UUID, Board> boards = new HashMap<>();

    public PartySidebar(PartyService service) {
        this.service = service;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) clear();
    }

    public void update() {
        if (!enabled) return;
        for (PartyView party : service.allParties()) {
            if (party.size() < MIN_MEMBERS) continue;
            String title = "§b§l파티 §f(" + party.size() + "/" + service.settings().maxSize() + ")";
            List<String> lines = party.members().stream().map(member -> line(party, member)).toList();
            for (UUID member : party.members()) {
                Player player = Bukkit.getPlayer(member);
                if (player != null) show(player, title, lines);
            }
        }
        boards.keySet().stream().filter(this::shouldHide).toList().forEach(this::hide);
    }

    public void forget(Player player) {
        boards.remove(player.getUniqueId());
    }

    public void clear() {
        List.copyOf(boards.keySet()).forEach(this::hide);
    }

    private boolean shouldHide(UUID player) {
        return service.partyOf(player).map(party -> party.size() < MIN_MEMBERS).orElse(true);
    }

    private void show(Player player, String title, List<String> lines) {
        Board board = boards.computeIfAbsent(player.getUniqueId(), ignored -> new Board());
        board.show(title, lines);
        // 다른 플러그인의 점수판을 보고 있으면 빼앗지 않는다. 기본 점수판으로 돌아오면 그때 보여 준다.
        if (player.getScoreboard().equals(Bukkit.getScoreboardManager().getMainScoreboard())) player.setScoreboard(board.scoreboard);
    }

    private void hide(UUID uuid) {
        Board board = boards.remove(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.getScoreboard().equals(board.scoreboard)) {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
    }

    private String line(PartyView party, UUID member) {
        String name = (party.isLeader(member) ? "§6★ " : "  ") + "§f" + service.nameOf(member) + " ";
        Player player = Bukkit.getPlayer(member);
        if (player == null) return name + "§8접속 끊김";
        return name + switch (service.stateOf(member)) {
            case DOWNED -> "§c쓰러짐";
            case SPECTATING -> "§7관전";
            case NORMAL -> player.isDead() ? "§c사망" : health(player);
        };
    }

    private static String health(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        double max = attribute == null ? player.getHealth() : attribute.getValue();
        double ratio = max <= 0 ? 0 : player.getHealth() / max;
        String color = ratio > 0.5 ? "§a" : ratio > 0.2 ? "§e" : "§c";
        // 0.4가 남았을 때 0으로 보이지 않게 올린다
        return color + (long) Math.ceil(player.getHealth()) + "§7/" + (long) Math.ceil(max);
    }
}
