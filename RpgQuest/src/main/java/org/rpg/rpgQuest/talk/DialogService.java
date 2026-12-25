package org.rpg.rpgQuest.talk;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.rpg.rpgQuest.content.Content;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 대사를 채팅에 한 줄씩 보여 주고 대답을 받는다. {@link #tick}을 1틱마다 부른다. */
public final class DialogService {

    /** @param text 버튼에 보일 글. 색도 넣는다 */
    public record Choice(String text, Runnable action) {
    }

    private static final class Dialog {
        private final int id;
        private final String npc;
        private final Location origin;
        private final Deque<String> lines;
        /** 대사를 모두 보여 준 뒤에 고를 것. 없으면 비어 있다. */
        private final List<Choice> choices;
        /** 고를 것이 없을 때, 마지막 대사를 보여 준 뒤에 할 일. */
        private final Runnable onEnd;
        private int wait;

        private Dialog(int id, String npc, Location origin, List<String> lines, List<Choice> choices, Runnable onEnd) {
            this.id = id;
            this.npc = npc;
            this.origin = origin;
            this.lines = new ArrayDeque<>(lines);
            this.choices = choices;
            this.onEnd = onEnd;
        }
    }

    private final Content content;
    private final Map<UUID, Dialog> dialogs = new HashMap<>();
    private int nextId;

    public DialogService(Content content) {
        this.content = content;
    }

    /** 대사를 보여 주고, 끝나면 onEnd를 부른다. 도중에 끊기면 부르지 않는다. 하던 대화는 끊긴다. */
    public void say(Player player, String npc, List<String> lines, Runnable onEnd) {
        begin(player, new Dialog(nextId++, npc, player.getLocation(), lines, List.of(), onEnd));
    }

    public void ask(Player player, String npc, List<String> lines, List<Choice> choices) {
        begin(player, new Dialog(nextId++, npc, player.getLocation(), lines, choices, null));
    }

    private void begin(Player player, Dialog dialog) {
        dialogs.put(player.getUniqueId(), dialog);
        next(player, dialog);
    }

    /** 다음 줄을 바로 보여 준다. 이 인물과 대화 중이 아니면 false. */
    public boolean skip(Player player, String npc) {
        Dialog dialog = dialogs.get(player.getUniqueId());
        if (dialog == null || !dialog.npc.equals(npc)) return false;
        next(player, dialog);
        return true;
    }

    private void next(Player player, Dialog dialog) {
        if (!dialog.lines.isEmpty()) {
            player.sendMessage(format(player, dialog.npc, dialog.lines.removeFirst()));
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.2f, 1.6f);
            dialog.wait = content.settings().lineTicks();
        }
        if (!dialog.lines.isEmpty()) return;
        if (!dialog.choices.isEmpty()) {
            showChoices(player, dialog);
            return;
        }
        dialogs.remove(player.getUniqueId(), dialog);
        dialog.onEnd.run();
    }

    /** "@ "는 이름 없는 설명, "@odin 대사"는 다른 인물의 대사다. */
    private String format(Player player, String npc, String line) {
        String text = line.replace("{player}", player.getName());
        if (text.startsWith("@ ")) return "§7§o" + text.substring(2);
        String speaker = npc;
        if (text.startsWith("@") && text.indexOf(' ') > 1) {
            speaker = text.substring(1, text.indexOf(' '));
            text = text.substring(text.indexOf(' ') + 1);
        }
        return "§e" + content.names().npc(speaker) + "§7: §f" + text;
    }

    private void showChoices(Player player, Dialog dialog) {
        ComponentBuilder builder = new ComponentBuilder("  ");
        for (int i = 0; i < dialog.choices.size(); i++) {
            builder.append(TextComponent.fromLegacy("[" + dialog.choices.get(i).text() + "§r]"), ComponentBuilder.FormatRetention.NONE)
                    .event(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/퀘스트 선택 " + dialog.id + " " + i))
                    .append(" ", ComponentBuilder.FormatRetention.NONE);
        }
        player.spigot().sendMessage(builder.create());
    }

    /** 채팅의 버튼을 눌렀을 때. 지난 대화의 버튼이면 아무 일도 하지 않는다. */
    public void choose(Player player, int dialogId, int index) {
        Dialog dialog = dialogs.get(player.getUniqueId());
        if (dialog == null || dialog.id != dialogId || !dialog.lines.isEmpty() || index < 0 || index >= dialog.choices.size()) return;
        dialogs.remove(player.getUniqueId());
        dialog.choices.get(index).action().run();
    }

    public void tick(Player player) {
        Dialog dialog = dialogs.get(player.getUniqueId());
        if (dialog == null) return;
        double range = content.settings().range();
        Location now = player.getLocation();
        if (player.isDead() || !now.getWorld().equals(dialog.origin.getWorld()) || now.distanceSquared(dialog.origin) > range * range) {
            dialogs.remove(player.getUniqueId());
            player.sendMessage("§7대화가 끊겼습니다.");
            return;
        }
        if (!dialog.lines.isEmpty() && --dialog.wait <= 0) next(player, dialog);
    }

    public void forget(Player player) {
        dialogs.remove(player.getUniqueId());
    }
}
