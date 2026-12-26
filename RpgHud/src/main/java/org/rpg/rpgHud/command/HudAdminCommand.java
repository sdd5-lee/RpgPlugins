package org.rpg.rpgHud.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgHud.pack.PackService;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** /화면관리: 누가 리소스팩을 받았는지 보고, 설정을 열고, 그림을 바꾼 뒤 다시 만든다. */
public final class HudAdminCommand implements TabExecutor {

    private static final List<String> ACTIONS = List.of("확인", "설정", "다시만들기");

    private final PackService pack;
    private final Consumer<Player> openSettings;
    private final Supplier<List<String>> rebuild;

    /** @param rebuild 리소스팩을 다시 만들고 쓸 수 없는 그림의 설명을 돌려준다 */
    public HudAdminCommand(PackService pack, Consumer<Player> openSettings, Supplier<List<String>> rebuild) {
        this.pack = pack;
        this.openSettings = openSettings;
        this.rebuild = rebuild;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (args.length == 0 ? "" : args[0]) {
            case "확인" -> check(sender);
            case "설정" -> {
                if (sender instanceof Player player) openSettings.accept(player);
                else sender.sendMessage("§c게임 안에서만 쓸 수 있습니다.");
            }
            case "다시만들기" -> {
                List<String> problems = rebuild.get();
                sender.sendMessage(problems.isEmpty() ? "§a[화면] 리소스팩을 다시 만들어 보냈습니다." : "§e[화면] 리소스팩을 다시 만들었지만 쓸 수 없는 그림이 있습니다.");
                problems.forEach(problem -> sender.sendMessage("§7- " + problem));
            }
            default -> {
                sender.sendMessage("§6[화면] §f/화면관리 확인 §7- 유저마다 리소스팩을 받았는지 봅니다.");
                sender.sendMessage("§6[화면] §f/화면관리 설정 §7- 설정 창을 엽니다.");
                sender.sendMessage("§6[화면] §f/화면관리 다시만들기 §7- plugins/RpgHud의 icons(버프)와 images(창, 바) 폴더의 그림을 바꾼 뒤 적용합니다.");
            }
        }
        return true;
    }

    private void check(CommandSender sender) {
        if (Bukkit.getOnlinePlayers().isEmpty()) sender.sendMessage("§6[화면] §7접속한 유저가 없습니다.");
        for (Player player : Bukkit.getOnlinePlayers()) {
            String address = pack.address(player);
            sender.sendMessage("§6[화면] §f" + player.getName() + " " + (pack.hasPack(player) ? "§a받음" : "§c받지 않음") + " §8" + (address == null ? "보낼 수 없음" : address));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 ? ACTIONS.stream().filter(action -> action.startsWith(args[0])).toList() : List.of();
    }
}
