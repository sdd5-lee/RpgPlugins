package org.rpg.rpgDungeon.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.RpgDungeon;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.gui.DungeonMenu;
import org.rpg.rpgDungeon.gui.EntryMenu;
import org.rpg.rpgDungeon.run.Text;

import java.util.Collection;
import java.util.List;

/** /던전 */
public final class DungeonCommand implements TabExecutor {

    private final RpgDungeon plugin;

    public DungeonCommand(RpgDungeon plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.PREFIX + "접속한 유저만 쓸 수 있습니다.");
            return true;
        }
        if (args.length == 0) {
            new DungeonMenu(plugin).open(player);
            return true;
        }
        switch (args[0]) {
            case "입장" -> enter(player, args);
            case "나가기" -> {
                if (plugin.runs().of(player) == null) player.sendMessage(Text.PREFIX + "들어가 있는 던전이 없습니다.");
                else plugin.runs().leave(player);
            }
            case "취소" -> {
                if (plugin.entrance().isWaiting(player)) plugin.entrance().cancel(player);
                else player.sendMessage(Text.PREFIX + "기다리는 던전이 없습니다.");
            }
            default -> player.sendMessage(Text.PREFIX + "§7/던전, /던전 입장 <던전>, /던전 나가기, /던전 취소");
        }
        return true;
    }

    private void enter(Player player, String[] args) {
        Dungeon dungeon = args.length < 2 ? null : find(plugin, args, 1);
        if (dungeon == null) player.sendMessage(Text.PREFIX + (args.length < 2 ? "들어갈 던전을 적어 주세요." : "없는 던전입니다."));
        else new EntryMenu(plugin, dungeon, null).open(player);
    }

    /** 항목 이름이나 보이는 이름으로 찾는다. 보이는 이름에는 띄어쓰기가 있을 수 있다. 없으면 null. */
    static Dungeon find(RpgDungeon plugin, String[] args, int from) {
        String text = String.join("", List.of(args).subList(from, args.length));
        Dungeon byId = plugin.content().dungeons().get(args[from]);
        if (byId != null) return byId;
        return plugin.content().dungeons().all().stream().filter(dungeon -> dungeon.name().replaceAll("§.| ", "").equals(text)).findFirst().orElse(null);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return complete(List.of("입장", "나가기", "취소"), args[0]);
        return args.length == 2 && args[0].equals("입장") ? complete(plugin.content().dungeons().ids(), args[1]) : List.of();
    }

    static List<String> complete(Collection<String> options, String typed) {
        return options.stream().filter(option -> option.startsWith(typed)).toList();
    }
}
