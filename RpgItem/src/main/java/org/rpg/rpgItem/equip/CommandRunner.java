package org.rpg.rpgItem.equip;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandException;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.rpg.rpgItem.content.CommandText;
import org.rpg.rpgItem.content.EffectDef;

import java.util.logging.Level;
import java.util.logging.Logger;

/** 장비의 명령어를 실행한다. */
record CommandRunner(Logger logger) {

    /** @param target 없으면 null. 이때 대상이 들어가는 명령어는 실행하지 않는다 */
    void run(Player player, EffectDef.RunCommand command, LivingEntity target, boolean log) {
        if (target == null && command.text().contains(CommandText.TARGET)) return;
        String text = CommandText.fill(command.text(), player, target);
        String what = player.getName() + "의 장비, " + (command.console() ? "콘솔" : "유저") + " 권한: /" + text;
        if (log) logger.info("명령어 실행 (" + what + ")");
        try {
            boolean found = command.console() ? Bukkit.dispatchCommand(Bukkit.getConsoleSender(), text) : asPlayer(player, text);
            if (!found) logger.warning("없는 명령어입니다 (" + what + ")");
        } catch (CommandException e) {
            logger.log(Level.WARNING, "명령어에서 오류가 났습니다 (" + what + ")", e);
        }
    }

    /** 보스전 중 이동 금지처럼 직접 입력한 명령어에 거는 제한을 장비로 피하지 못하게, 입력했을 때와 같은 이벤트를 먼저 부른다. */
    private static boolean asPlayer(Player player, String text) {
        PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(player, "/" + text);
        Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled() || Bukkit.dispatchCommand(event.getPlayer(), event.getMessage().substring(1));
    }
}
