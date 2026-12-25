package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.EffectText;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.Trigger;
import org.rpg.rpgItem.edit.AbilityEditor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/** 장비에 든 능력 하나를 고치는 창. 고친 값은 이 장비에만 적용된다. */
final class AbilityEditMenu extends EquipmentMenu {

    private static final int SUMMARY_SLOT = 4;
    private static final int NAME_SLOT = 19;
    private static final int TEXT_SLOT = 20;
    private static final int TRIGGER_SLOT = 21;
    private static final int CHANCE_SLOT = 22;
    private static final int COOLDOWN_SLOT = 23;
    private static final int SELF_HEALTH_SLOT = 24;
    private static final int TARGET_HEALTH_SLOT = 25;
    private static final int[] ACTION_SLOTS = {28, 29, 30, 31, 32, 33, 34};
    private static final int ADD_COMMAND_SLOT = 40;
    private static final int RESET_SLOT = 49;
    private static final int REMOVE_SLOT = 53;
    private static final String AUTO = "자동";

    /** 능력이 하는 일에서 창으로 고칠 수 있는 숫자. */
    private record Value<T extends EffectDef.Action>(String key, String label, double step, double min, double max, ToDoubleFunction<T> now) {
    }

    private final String effectId;

    AbilityEditMenu(Menus menus, String id, String effectId) {
        super(menus, id, "§8능력: " + id);
        this.effectId = effectId;
    }

    /** 그사이 뺐으면 null. */
    private EffectDef effect(ItemDef.Equipment def) {
        return def.effects().stream().filter(effect -> effect.id().equals(effectId)).findFirst().orElse(null);
    }

    @Override
    void draw(Player player, ItemDef.Equipment def) {
        EffectDef effect = effect(def);
        if (effect == null) {
            set(22, button(Material.BARRIER, "§c이 장비에서 뺀 능력입니다.", List.of()));
            return;
        }
        boolean own = menus.abilities().isOwn(id, effectId);
        set(SUMMARY_SLOT, AbilityListMenu.icon(effect, List.of(own ? "§7이 장비에서만 고친 값입니다." : "§7준비된 값 그대로입니다.")));
        set(NAME_SLOT, button(Material.NAME_TAG, "§f이름: " + effect.name(), List.of("§7클릭하면 채팅으로 입력합니다.")));
        set(TEXT_SLOT, button(Material.WRITABLE_BOOK, "§f설명", List.of("§7클릭하면 채팅으로 입력합니다. 줄은 | 로 나눕니다.",
                "§7'" + AUTO + "'을 입력하면 수치에 맞춰 저절로 씁니다.")));
        set(TRIGGER_SLOT, button(Material.TRIPWIRE_HOOK, "§f언제: " + effect.trigger().phrase(), triggerLines(def, effect)));
        set(CHANCE_SLOT, value(Material.RABBIT_FOOT, "확률", effect.chance(), "%"));
        set(COOLDOWN_SLOT, value(Material.CLOCK, "재사용 대기", effect.cooldownSeconds(), "초"));
        set(SELF_HEALTH_SLOT, healthLimit(Material.APPLE, "자신의 체력 조건", effect.selfHealthBelow()));
        set(TARGET_HEALTH_SLOT, healthLimit(Material.ROTTEN_FLESH, "대상의 체력 조건", effect.targetHealthBelow()));
        for (int i = 0; i < Math.min(effect.actions().size(), ACTION_SLOTS.length); i++) drawAction(ACTION_SLOTS[i], effect.actions().get(i));
        set(ADD_COMMAND_SLOT, button(Material.COMMAND_BLOCK, "§a명령어 더하기", List.of("§7이 능력이 발동할 때 명령어도 실행합니다.")));
        if (own && menus.editor().preset(effectId) != null) {
            set(RESET_SLOT, button(Material.WATER_BUCKET, "§e준비된 값으로 되돌리기", List.of()));
        }
        set(REMOVE_SLOT, button(Material.LAVA_BUCKET, "§c이 능력 빼기", List.of()));
    }

    private static List<Trigger> triggers(ItemDef.Equipment def) {
        return Arrays.stream(Trigger.values()).filter(trigger -> trigger.worksIn(def.slot())).toList();
    }

    private static List<String> triggerLines(ItemDef.Equipment def, EffectDef effect) {
        List<String> lines = new ArrayList<>();
        lines.add("§7왼쪽 다음 · 오른쪽 이전");
        for (Trigger trigger : triggers(def)) lines.add((trigger == effect.trigger() ? "§a▶ " : "§8· ") + trigger.phrase());
        return lines;
    }

    private static ItemStack value(Material material, String label, double value, String unit) {
        return button(material, "§f" + label + ": " + EffectText.number(value) + unit, List.of(STEP_HELP, TYPE_HELP));
    }

    private static ItemStack healthLimit(Material material, String label, double value) {
        return button(material, "§f" + label + ": " + (value >= 100 ? "없음" : EffectText.number(value) + "% 이하"), List.of(STEP_HELP, TYPE_HELP, "§7100이면 조건이 없습니다."));
    }

    private void drawAction(int slot, EffectDef.Action action) {
        if (action instanceof EffectDef.RunCommand(String text, boolean console)) {
            set(slot, button(console ? Material.REPEATING_COMMAND_BLOCK : Material.COMMAND_BLOCK, "§f/" + text,
                    List.of("§7실행 권한: " + (console ? "§c콘솔 (모든 명령어)" : "§a장비를 쓴 유저"),
                            "§7왼쪽: 명령어 바꾸기 · 오른쪽: 실행 권한 바꾸기", "§7쉬프트+오른쪽: 명령어 빼기")));
            return;
        }
        List<String> lines = new ArrayList<>();
        List<? extends Value<?>> values = values(action);
        for (Value<?> value : values) lines.add("§7" + value.label() + ": §f" + EffectText.number(now(value, action)));
        if (!values.isEmpty()) lines.add("§7왼쪽/오른쪽: " + values.getFirst().label() + " ±" + EffectText.number(values.getFirst().step()));
        if (values.size() > 1) lines.add("§7쉬프트+왼쪽/오른쪽: " + values.get(1).label() + " ±" + EffectText.number(values.get(1).step()));
        if (!values.isEmpty()) lines.add("§7Q: " + values.getFirst().label() + " 직접 입력");
        set(slot, button(material(action), "§f" + name(action), lines));
    }

    private static String name(EffectDef.Action action) {
        return switch (action) {
            case EffectDef.Damage damage -> damage.radius() > 0 ? "주변 피해" : "피해";
            case EffectDef.Buff buff -> "효과: " + buff.buff();
            case EffectDef.Heal ignored -> "회복";
            case EffectDef.Push ignored -> "밀어내기";
            case EffectDef.Mark ignored -> "스킬 한 번 더";
            case EffectDef.Lightning ignored -> "번개 모양";
            case EffectDef.PlaySound sound -> "소리: " + sound.sound();
            case EffectDef.ShowParticle particle -> "입자: " + particle.particle().name().toLowerCase(Locale.ROOT);
            case EffectDef.RunCommand command -> command.text();
        };
    }

    private static Material material(EffectDef.Action action) {
        return switch (action) {
            case EffectDef.Damage ignored -> Material.IRON_SWORD;
            case EffectDef.Buff ignored -> Material.POTION;
            case EffectDef.Heal ignored -> Material.GOLDEN_APPLE;
            case EffectDef.Push ignored -> Material.PISTON;
            case EffectDef.Mark ignored -> Material.ECHO_SHARD;
            case EffectDef.Lightning ignored -> Material.LIGHTNING_ROD;
            case EffectDef.PlaySound ignored -> Material.NOTE_BLOCK;
            case EffectDef.ShowParticle ignored -> Material.FIREWORK_STAR;
            case EffectDef.RunCommand ignored -> Material.COMMAND_BLOCK;
        };
    }

    private static List<? extends Value<?>> values(EffectDef.Action action) {
        return switch (action) {
            case EffectDef.Damage damage when damage.radius() > 0 -> List.of(
                    new Value<EffectDef.Damage>("power", "피해(%)", 10, 1, 10_000, EffectDef.Damage::power),
                    new Value<EffectDef.Damage>("radius", "거리(칸)", 1, 1, 20, EffectDef.Damage::radius));
            case EffectDef.Damage ignored -> List.of(new Value<EffectDef.Damage>("power", "피해(%)", 10, 1, 10_000, EffectDef.Damage::power));
            case EffectDef.Buff ignored -> List.of(
                    new Value<EffectDef.Buff>("seconds", "시간(초)", 1, 0.5, 3600, EffectDef.Buff::seconds),
                    new Value<EffectDef.Buff>("tier", "단계", 1, 1, 3, EffectDef.Buff::tier));
            case EffectDef.Heal ignored -> List.of(new Value<EffectDef.Heal>("percent", "회복(최대 체력의 %)", 1, 0.5, 100, EffectDef.Heal::percent));
            case EffectDef.Push ignored -> List.of(new Value<EffectDef.Push>("power", "힘(0보다 작으면 끌어당김)", 0.1, -3, 3, EffectDef.Push::power));
            case EffectDef.Mark ignored -> List.of(new Value<EffectDef.Mark>("seconds", "시간(초)", 1, 1, 60, EffectDef.Mark::seconds));
            default -> List.of();
        };
    }

    @SuppressWarnings("unchecked") // values가 그 일의 종류에 맞는 것만 돌려준다
    private static <T extends EffectDef.Action> double now(Value<T> value, EffectDef.Action action) {
        return value.now().applyAsDouble((T) action);
    }

    @Override
    void onClick(Player player, ItemDef.Equipment def, int slot, ClickType click) {
        EffectDef effect = effect(def);
        if (effect == null) return;
        switch (slot) {
            case NAME_SLOT -> ask(player, "능력의 이름을 입력하세요.", text -> set(player, "name", text));
            case TEXT_SLOT -> ask(player, "설명을 입력하세요. 줄은 | 로 나누고, 저절로 쓰게 하려면 '" + AUTO + "'을 입력하세요.",
                    text -> set(player, "description", text.equals(AUTO) ? List.of() : EquipmentEditMenu.lines(text)));
            case TRIGGER_SLOT -> attempt(player, () -> set(player, "trigger", cycle(triggers(def), effect.trigger(), click).id()));
            case CHANCE_SLOT -> number(player, click, "확률", effect.chance(), 1, 1, 100, value -> set(player, "chance", compact(value)));
            case COOLDOWN_SLOT -> number(player, click, "재사용 대기", effect.cooldownSeconds(), 1, 0, 86_400, value -> set(player, "cooldown", compact(value)));
            case SELF_HEALTH_SLOT -> number(player, click, "자신의 체력 조건", effect.selfHealthBelow(), 1, 1, 100,
                    value -> set(player, "self-health-below", compact(value)));
            case TARGET_HEALTH_SLOT -> number(player, click, "대상의 체력 조건", effect.targetHealthBelow(), 1, 1, 100,
                    value -> set(player, "target-health-below", compact(value)));
            case ADD_COMMAND_SLOT -> {
                AbilityEditor.requireCommandPermission(player);
                ask(player, "실행할 명령어를 맨 앞의 / 없이 입력하세요.", text -> {
                    AbilityEditor.requireCommandPermission(player);
                    menus.abilities().addCommandAction(id, effectId, text);
                });
            }
            case RESET_SLOT -> {
                if (menus.editor().preset(effectId) != null) attempt(player, () -> menus.abilities().reset(id, effectId));
            }
            case REMOVE_SLOT -> {
                attempt(player, () -> menus.abilities().remove(id, effectId));
                back(player);
            }
            default -> {
                for (int i = 0; i < Math.min(effect.actions().size(), ACTION_SLOTS.length); i++) {
                    if (ACTION_SLOTS[i] == slot) clickAction(player, i, effect.actions().get(i), click);
                }
            }
        }
    }

    private void set(Player player, String key, Object value) {
        checkPermission(player);
        menus.abilities().changeValue(id, effectId, key, value);
    }

    private void changeAction(Player player, int index, EffectDef.Action action, String key, Object value) {
        checkPermission(player);
        menus.abilities().changeAction(id, effectId, index, action, key, value);
    }

    /** 재사용 대기나 확률만 바꿔도 명령어가 더 자주 실행되므로, 명령어가 든 능력은 통째로 명령어 권한이 있어야 고친다. */
    private void checkPermission(Player player) {
        ItemDef.Equipment def = def();
        EffectDef effect = def == null ? null : effect(def);
        if (effect != null && effect.hasCommand()) AbilityEditor.requireCommandPermission(player);
    }

    private void clickAction(Player player, int index, EffectDef.Action action, ClickType click) {
        if (action instanceof EffectDef.RunCommand command) {
            clickCommand(player, index, command, click);
            return;
        }
        List<? extends Value<?>> values = values(action);
        int which = click.isShiftClick() ? 1 : 0;
        if (which >= values.size()) return;
        Value<?> value = values.get(which);
        // 쉬프트는 10배가 아니라 두 번째 숫자를 고르는 데 썼다
        ClickType single = click == ClickType.DROP ? click : click.isRightClick() ? ClickType.RIGHT : click.isLeftClick() ? ClickType.LEFT : click;
        number(player, single, value.label(), now(value, action), value.step(), value.min(), value.max(),
                changed -> changeAction(player, index, action, value.key(), compact(changed)));
    }

    private void clickCommand(Player player, int index, EffectDef.RunCommand command, ClickType click) {
        AbilityEditor.requireCommandPermission(player);
        if (click == ClickType.SHIFT_RIGHT) {
            attempt(player, () -> menus.abilities().removeAction(id, effectId, index));
        } else if (click.isRightClick()) {
            attempt(player, () -> changeAction(player, index, command, "as", command.console() ? "player" : "console"));
        } else if (click.isLeftClick()) {
            ask(player, "새 명령어를 맨 앞의 / 없이 입력하세요. 지금: /" + command.text(),
                    text -> changeAction(player, index, command, "command", text));
        }
    }

    @Override
    void back(Player player) {
        new AbilityListMenu(menus, id).open(player);
    }
}
