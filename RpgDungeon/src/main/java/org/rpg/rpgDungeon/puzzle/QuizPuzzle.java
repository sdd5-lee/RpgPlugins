package org.rpg.rpgDungeon.puzzle;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgDungeon.content.Puzzle;
import org.rpg.rpgDungeon.run.Device;
import org.rpg.rpgDungeon.run.Run;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 문제 맞히기. 정한 수만큼 이어서 맞혀야 한다. 문제는 모두에게 같다. */
final class QuizPuzzle extends PuzzleStage {

    private Device device;
    private List<Puzzle.Question> deck = List.of();
    private Puzzle.Question question;
    private int streak;

    QuizPuzzle(Run run, Puzzle puzzle) {
        super(run, puzzle);
    }

    @Override
    protected void begin() {
        List<Location> spots = run.spots(puzzle.spots());
        device = Device.place(run, spots.isEmpty() ? run.center() : spots.getFirst(), puzzle.block() != null || !spots.isEmpty() ? puzzle.block() : Material.LECTERN);
        device.light(Material.ENCHANTING_TABLE, Color.AQUA);
        device.label("§b눌러서 답하기");
        next();
    }

    private void next() {
        if (deck.isEmpty()) {
            deck = new ArrayList<>(puzzle.questions());
            Collections.shuffle(deck);
        }
        question = deck.removeLast();
    }

    @Override
    protected void play() {
    }

    @Override
    public boolean click(Player player, Block block) {
        if (!device.is(block)) return false;
        new QuizMenu(question).open(player);
        return true;
    }

    private void answer(Player player, Puzzle.Question asked, String chosen) {
        if (run.stage() != this || run.member(player) == null || !run.member(player).canAct()) return;
        if (asked != question) {
            player.sendMessage("§7다른 사람이 먼저 답해서 문제가 바뀌었습니다.");
            return;
        }
        next();
        if (!chosen.equals(asked.answers().getFirst())) {
            streak = 0;
            run.broadcast("§c" + player.getName() + "님이 틀렸습니다. 처음부터 다시 맞혀야 합니다.");
            wrong(player);
        } else if (++streak >= puzzle.need()) {
            solve();
        } else {
            cheer("맞혔습니다. " + streak + "/" + puzzle.need());
        }
    }

    @Override
    protected double progress() {
        return (double) streak / puzzle.need();
    }

    @Override
    protected String state() {
        return "이어서 맞힌 수 " + streak + "/" + puzzle.need();
    }

    @Override
    public void stop() {
        device.remove();
    }

    private final class QuizMenu extends Menu {

        private static final int ASK_SLOT = 4;
        private static final int FIRST_ANSWER = 19;

        private final Puzzle.Question asked;
        private final List<String> answers;

        private QuizMenu(Puzzle.Question asked) {
            super(run.services().plugin(), 4, "문제 맞히기");
            this.asked = asked;
            answers = new ArrayList<>(asked.answers());
            Collections.shuffle(answers);
        }

        @Override
        protected void draw(Player player) {
            set(ASK_SLOT, button(Material.BOOK, "§e" + asked.ask(), List.of("§7아래에서 답을 고르세요")));
            for (int i = 0; i < answers.size(); i++) set(FIRST_ANSWER + i, button(Material.PAPER, "§f" + answers.get(i), List.of()));
        }

        @Override
        protected void onClick(Player player, int slot, ClickType click) {
            int index = slot - FIRST_ANSWER;
            if (index < 0 || index >= answers.size()) return;
            player.closeInventory();
            answer(player, asked, answers.get(index));
        }
    }
}
