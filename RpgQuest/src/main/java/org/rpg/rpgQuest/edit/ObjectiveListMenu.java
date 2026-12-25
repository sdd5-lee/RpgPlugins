package org.rpg.rpgQuest.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.ElementListMenu;
import org.rpg.rpgCore.settings.ElementType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Node;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgQuest.content.Objective;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** 퀘스트의 목표 목록. 종류를 먼저 고르고 나서 값을 채운다. */
final class ObjectiveListMenu extends ElementListMenu {

    /** 아직 목록에 넣지 않은 목표. */
    private record Draft(ConfigurationSection get) implements Node {
        @Override
        public void change(Consumer<ConfigurationSection> edit) {
            edit.accept(get);
        }
    }

    private final Function<ConfigurationSection, List<Field>> fields;

    ObjectiveListMenu(SettingsMenu owner, String path, Function<ConfigurationSection, List<Field>> fields, Runnable back) {
        super(owner.editing(), "§8목표", owner.node(), path, new ElementType("목표", Material.TARGET, now -> nameOf(now.getString("type", "")), fields, draft -> {
        }), back);
        this.fields = fields;
    }

    private static String nameOf(String type) {
        for (Objective.Type each : Objective.Type.values()) if (each.id().equals(type)) return each.displayName();
        return type;
    }

    @Override
    protected void add(Player player) {
        new TypeMenu(() -> show(player)).open(player);
    }

    private final class TypeMenu extends PagedMenu<Objective.Type> {

        private TypeMenu(Runnable back) {
            super(editing.plugin(), "§8더할 목표", back);
        }

        @Override
        protected List<Objective.Type> entries(Player player) {
            return List.of(Objective.Type.values());
        }

        @Override
        protected ItemStack icon(Player player, Objective.Type type) {
            return button(switch (type) {
                case KILL -> Material.IRON_SWORD;
                case BOSS -> Material.WITHER_SKELETON_SKULL;
                case ITEM -> Material.CHEST;
                case VISIT -> Material.COMPASS;
                case TALK -> Material.PLAYER_HEAD;
                case CHECK -> Material.TRIPWIRE_HOOK;
            }, "§f" + type.displayName(), List.of());
        }

        @Override
        protected void onPick(Player player, Objective.Type type, ClickType click) {
            ConfigurationSection draft = Sections.copy(null);
            draft.set("type", type.id());
            draft(player, editing, type.displayName(), new Draft(draft), fields);
        }
    }
}
