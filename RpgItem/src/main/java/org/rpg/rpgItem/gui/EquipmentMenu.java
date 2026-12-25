package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgItem.content.EffectText;
import org.rpg.rpgItem.content.ItemDef;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

/** 장비 하나를 고치는 창들의 바탕. 바꿀 때마다 바로 저장하고 적용한다. */
abstract class EquipmentMenu extends Menu {

    static final int BACK_SLOT = 45;
    static final String STEP_HELP = "§7왼쪽 + · 오른쪽 - · 쉬프트 10배";
    static final String TYPE_HELP = "§7Q: 숫자를 직접 입력";

    final Menus menus;
    final String id;

    EquipmentMenu(Menus menus, String id, String title) {
        super(menus.plugin(), 6, title);
        this.menus = menus;
        this.id = id;
    }

    abstract void draw(Player player, ItemDef.Equipment def);

    abstract void onClick(Player player, ItemDef.Equipment def, int slot, ClickType click);

    abstract void back(Player player);

    @Override
    protected final void draw(Player player) {
        set(BACK_SLOT, button(Material.OAK_DOOR, "§f뒤로", List.of()));
        ItemDef.Equipment def = def();
        if (def == null) set(22, button(Material.BARRIER, "§c없어진 장비입니다.", List.of()));
        else draw(player, def);
    }

    @Override
    protected final void onClick(Player player, int slot, ClickType click) {
        ItemDef.Equipment def = def();
        if (slot == BACK_SLOT) {
            back(player);
        } else if (def != null) {
            try {
                onClick(player, def, slot, click);
            } catch (IllegalArgumentException e) {
                player.sendMessage("§c[장비관리] " + e.getMessage());
            }
        }
    }

    final ItemDef.Equipment def() {
        return menus.content().get().item(id) instanceof ItemDef.Equipment def ? def : null;
    }

    /** 다른 창에서 돌아오거나 채팅을 입력한 뒤에도 최신 내용을 보여 준다. */
    final void show(Player player) {
        if (isOpenFor(player)) refresh(player);
        else open(player);
    }

    /** 바꾸고 다시 그린다. 규칙에 맞지 않으면 이유를 알린다. */
    final void attempt(Player player, Runnable change) {
        try {
            change.run();
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c[장비관리] " + e.getMessage());
        }
        show(player);
    }

    final void change(Player player, Consumer<ConfigurationSection> change) {
        attempt(player, () -> menus.editor().change(id, change));
    }

    /** 채팅으로 물어보고 이 창으로 돌아온다. */
    final void ask(Player player, String question, Consumer<String> answer) {
        askThen(player, question, text -> {
            answer.accept(text);
            return this;
        });
    }

    /** 채팅으로 물어보고 answer가 돌려준 창을 연다. */
    final void askThen(Player player, String question, Function<String, EquipmentMenu> answer) {
        ChatPrompt.ask(plugin(), player, question, text -> {
            AtomicReference<EquipmentMenu> next = new AtomicReference<>(this);
            menus.editing().run(player, () -> next.set(answer.apply(text)));
            next.get().show(player);
        }, () -> show(player));
    }

    /** 클릭에 따라 숫자를 바꾼다. */
    final void number(Player player, ClickType click, String label, double now, double step, double min, double max, DoubleConsumer set) {
        if (click == ClickType.DROP) {
            ask(player, label + "의 값을 입력하세요.", text -> set.accept(parse(text, min, max)));
        } else if (click.isLeftClick() || click.isRightClick()) {
            double delta = (click.isRightClick() ? -step : step) * (click.isShiftClick() ? 10 : 1);
            attempt(player, () -> set.accept(Math.clamp(round(now + delta), min, max)));
        }
    }

    private static double parse(String text, double min, double max) {
        double value;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("숫자가 아닙니다: " + text);
        }
        if (!(value >= min && value <= max)) {
            throw new IllegalArgumentException(EffectText.number(min) + "부터 "
                    + EffectText.number(max) + "까지 쓸 수 있습니다: " + text);
        }
        return round(value);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    /** 정수면 정수로 저장해서 파일을 읽기 쉽게 한다. */
    static Number compact(double value) {
        return value == Math.rint(value) ? (Number) (int) value : (Number) value;
    }

    /** 목록에서 지금 값의 다음이나 이전 값. */
    static <T> T cycle(List<T> values, T now, ClickType click) {
        return values.get(Math.floorMod(values.indexOf(now) + (click.isRightClick() ? -1 : 1), values.size()));
    }
}
