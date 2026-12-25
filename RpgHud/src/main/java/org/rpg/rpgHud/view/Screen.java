package org.rpg.rpgHud.view;

import net.md_5.bungee.api.chat.BaseComponent;
import org.bukkit.entity.Player;
import org.rpg.rpgHud.draw.HudFrame;
import org.rpg.rpgHud.draw.HudPainter;

import java.util.function.Predicate;

/** 유저마다 리소스팩이 있으면 그림으로, 없으면 글자로 그린다. */
public final class Screen {

    private final Predicate<Player> pack;
    private HudPainter painter;

    /** @param pack 리소스팩을 받은 유저인지 */
    public Screen(HudPainter painter, Predicate<Player> pack) {
        this.painter = painter;
        this.pack = pack;
    }

    /** 리소스팩을 다시 만들면 그림의 글자가 바뀐다. */
    public void setPainter(HudPainter painter) {
        this.painter = painter;
    }

    boolean hasPack(Player player) {
        return pack.test(player);
    }

    BaseComponent paint(Player player, HudFrame frame) {
        return hasPack(player) ? painter.paint(frame) : HudPainter.paintText(frame);
    }

    /** 글 안에 넣는 효과의 그림. 리소스팩이 없으면 빈 글자. */
    String icon(Player player, String buff, boolean harmful) {
        return hasPack(player) ? painter.smallIcon(buff, harmful) : "";
    }

    String monsterBar(boolean elite, int fill, int trail) {
        return painter.monsterBar(elite, fill, trail);
    }
}
