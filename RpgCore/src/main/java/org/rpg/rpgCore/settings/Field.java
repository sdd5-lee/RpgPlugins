package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

/** 설정 창의 버튼 하나. {@link Fields}로 만든다. */
public abstract class Field {

    protected abstract ItemStack icon(ConfigurationSection now);

    protected abstract void click(SettingsMenu menu, Player player, ClickType click);

    /** 목록에서 보여 줄 한 줄. 보여 줄 것이 없으면 null. */
    protected String describe(ConfigurationSection now) {
        return null;
    }

    /** 새 항목을 만들 때 기본값을 넣는다. */
    protected void fill(ConfigurationSection draft) {
    }

    /** {@link Fields#kind}로 종류가 바뀐 뒤, 꼭 있어야 하는 값이 없거나 맞지 않으면 채운다. */
    protected void complete(ConfigurationSection section) {
    }
}
