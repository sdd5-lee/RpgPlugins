package org.rpg.rpgSkill.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.MappedNode;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 스킬 레벨에 따라 바뀌는 수치 하나. 숫자 하나, 레벨마다 더하기, 처음과 끝, 구간의 네 가지 모양을 오간다. */
final class LevelValueField extends Field {

    private static final double MAX = 1_000_000;
    private static final int FIRST = 10;

    private static final String FORM = "form";
    private static final String FIXED = "fixed";
    private static final String GROWTH = "per-level";
    private static final String ENDS = "end";
    private static final String STEPS = "steps";
    private static final String START = "start";

    private static final Field FORM_FIELD = Fields.kind(FORM, "모양", FIXED, () -> Fields.options(
            FIXED, "늘 같은 값", GROWTH, "레벨마다 더하기", ENDS, "처음과 끝", STEPS, "레벨 구간"));

    private final String path;
    private final String name;
    private final boolean removable;
    private final double step;
    private final List<String> help;

    /** @param removable Q로 지울 수 있는지 */
    LevelValueField(String path, String name, boolean removable, double step, String... help) {
        this.path = path;
        this.name = name;
        this.removable = removable;
        this.step = step;
        this.help = List.of(help);
    }

    @Override
    protected ItemStack icon(ConfigurationSection now) {
        List<String> lore = new ArrayList<>();
        help.forEach(line -> lore.add("§7" + line));
        lore.add("§8클릭: 고치기" + (removable ? " · Q: 지우기" : ""));
        return Menu.button(Material.PAPER, "§f" + name + ": §e" + text(now.get(path)), lore);
    }

    @Override
    protected String describe(ConfigurationSection now) {
        return now.contains(path) ? "§7" + name + ": §f" + text(now.get(path)) : null;
    }

    @Override
    protected void complete(ConfigurationSection section) {
        if (!removable && !section.contains(path)) section.set(path, FIRST);
    }

    @Override
    protected void click(SettingsMenu menu, Player player, ClickType click) {
        if (removable && (click == ClickType.DROP || click == ClickType.CONTROL_DROP)) {
            menu.change(player, section -> section.set(path, null));
            return;
        }
        new SettingsMenu(menu.editing(), "§8" + name, new MappedNode(menu.node(), this::read, this::write), this::fields, menu.returnTo(player)).open(player);
    }

    private List<Field> fields(ConfigurationSection now) {
        return switch (now.getString(FORM, FIXED)) {
            case GROWTH -> List.of(FORM_FIELD, number(START, "1레벨의 값"), number(GROWTH, "레벨마다 더하는 값"));
            case ENDS -> List.of(FORM_FIELD, number(START, "1레벨의 값"), number(ENDS, "최고 레벨의 값"));
            case STEPS -> List.of(FORM_FIELD, Fields.required(STEPS, "구간", "1=1", "'레벨=값'을 쉼표로 나눕니다.", "예: 1=1, 10=2, 20=3", "적은 레벨부터 다음 레벨 전까지 같은 값입니다."));
            default -> List.of(FORM_FIELD, number(START, "값"));
        };
    }

    private Field number(String path, String name) {
        return Fields.decimal(path, name, 0, step, -MAX, MAX);
    }

    // ==========================================
    // 파일의 네 가지 모양과 창의 값
    // ==========================================

    private ConfigurationSection read(ConfigurationSection parent) {
        ConfigurationSection result = Sections.copy(null);
        ConfigurationSection section = parent.getConfigurationSection(path);
        if (section == null) {
            result.set(FORM, FIXED);
            result.set(START, parent.getDouble(path));
            return result;
        }
        result.set(FORM, section.contains(STEPS) ? STEPS : section.contains(ENDS) ? ENDS : GROWTH);
        for (String key : List.of(START, GROWTH, ENDS)) result.set(key, section.getDouble(key));
        ConfigurationSection steps = section.getConfigurationSection(STEPS);
        if (steps != null) result.set(STEPS, String.join(", ", steps.getKeys(false).stream().map(level -> level + "=" + Sections.number(steps.getDouble(level))).toList()));
        return result;
    }

    private void write(ConfigurationSection parent, ConfigurationSection edited) {
        Number start = Sections.compact(edited.getDouble(START));
        parent.set(path, null);
        switch (edited.getString(FORM, FIXED)) {
            case GROWTH -> put(parent, Map.of(START, start, GROWTH, Sections.compact(edited.getDouble(GROWTH))));
            case ENDS -> put(parent, Map.of(START, start, ENDS, Sections.compact(edited.contains(ENDS) ? edited.getDouble(ENDS) : edited.getDouble(START))));
            case STEPS -> put(parent, Map.of(STEPS, steps(edited.getString(STEPS, "1=" + start))));
            default -> parent.set(path, start);
        }
    }

    private void put(ConfigurationSection parent, Map<String, ?> values) {
        ConfigurationSection section = parent.createSection(path);
        for (String key : List.of(START, GROWTH, ENDS)) if (values.containsKey(key)) section.set(key, values.get(key));
        if (values.containsKey(STEPS)) section.createSection(STEPS, (Map<?, ?>) values.get(STEPS));
    }

    private static Map<String, Number> steps(String text) {
        Map<String, Number> result = new LinkedHashMap<>();
        for (String part : text.split(",")) {
            String[] pair = part.split("=");
            try {
                if (pair.length != 2) throw new NumberFormatException(part);
                int level = Integer.parseInt(pair[0].strip());
                if (level < 1) throw new NumberFormatException(part);
                result.put(String.valueOf(level), Sections.compact(Double.parseDouble(pair[1].strip())));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("'레벨=값'을 쉼표로 나누어 적어 주세요. 예: 1=1, 10=2, 20=3", e);
            }
        }
        return result;
    }

    private static String text(Object raw) {
        if (raw instanceof Number number) return Sections.number(number.doubleValue());
        if (!(raw instanceof ConfigurationSection section)) return "§c입력해 주세요";
        ConfigurationSection steps = section.getConfigurationSection(STEPS);
        if (steps != null) return String.join(", ", steps.getKeys(false).stream().map(level -> level + "레벨 " + Sections.number(steps.getDouble(level))).toList());
        String start = Sections.number(section.getDouble(START));
        if (section.contains(ENDS)) return start + " ~ " + Sections.number(section.getDouble(ENDS));
        return start + " (레벨마다 " + (section.getDouble(GROWTH) < 0 ? "" : "+") + Sections.number(section.getDouble(GROWTH)) + ")";
    }
}
