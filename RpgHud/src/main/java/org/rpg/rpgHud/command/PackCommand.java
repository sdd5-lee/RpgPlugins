package org.rpg.rpgHud.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgHud.pack.PackService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** /리소스팩: 리소스팩을 다시 받는다. */
public final class PackCommand implements TabExecutor {

    private static final long WAIT_MILLIS = 10_000;

    private final PackService pack;
    private final Map<UUID, Long> asked = new HashMap<>();

    public PackCommand(PackService pack) {
        this.pack = pack;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c게임 안에서만 쓸 수 있습니다.");
            return true;
        }
        long now = System.currentTimeMillis();
        asked.values().removeIf(time -> now - time >= WAIT_MILLIS);
        if (asked.containsKey(player.getUniqueId())) {
            player.sendMessage("§c[화면] 방금 보냈습니다. 잠시 뒤에 다시 입력해 주세요.");
        } else if (pack.sendAgain(player)) {
            asked.put(player.getUniqueId(), now);
            player.sendMessage("§a[화면] 리소스팩을 보냈습니다.");
        } else {
            player.sendMessage("§c[화면] 지금은 리소스팩을 보낼 수 없습니다. 관리자에게 알려 주세요.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
