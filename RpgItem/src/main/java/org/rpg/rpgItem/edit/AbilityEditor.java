package org.rpg.rpgItem.edit;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.Trigger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 장비에 든 능력을 고친다. effects.yml의 능력을 고치면 그 장비에만 고친 복사본이 들어가고, 다른 장비는 그대로다.
 * 모든 메서드는 규칙에 맞지 않으면 IllegalArgumentException을 던지고 아무것도 바꾸지 않는다.
 */
public record AbilityEditor(EquipmentEditor equipment) {

    private static final String COMMAND_PERMISSION = "rpgitem.admin.command";
    private static final double NEW_COMMAND_COOLDOWN = 5;

    /**
     * 명령어는 콘솔이나 장비를 쓴 유저의 권한으로 실행된다. 유저 권한이어도 OP가 든 장비에 넣으면 OP의 권한을 얻게 되므로,
     * 장비를 고치는 권한만으로는 명령어를 넣거나 고칠 수 없게 한다. 채팅으로 답하는 사이에 권한이 바뀔 수 있어서 바꾸기 직전에도 확인한다.
     */
    public static void requireCommandPermission(Player player) {
        if (!player.hasPermission(COMMAND_PERMISSION)) {
            throw new IllegalArgumentException("명령어가 든 능력을 넣거나 고치려면 " + COMMAND_PERMISSION + " 권한이 필요합니다.");
        }
    }

    /** effects.yml의 능력을 넣는다. */
    public void add(String equipmentId, String effectId) {
        changeList(equipmentId, effects -> effects.add(effectId));
    }

    /** 명령어를 실행하는 능력을 새로 만들어 넣고 그 이름을 돌려준다. 유저 권한으로 시작한다. */
    public String addCommand(String equipmentId, String command) {
        ItemDef.Equipment def = equipment.get(equipmentId);
        String effectId = EquipmentEditor.newEffectId(def);
        Map<String, Object> own = new LinkedHashMap<>();
        own.put("id", effectId);
        own.put("name", "특별한 힘");
        own.put("min-grade", Grade.COMMON.id());
        own.put("trigger", (Trigger.RIGHT_CLICK.worksIn(def.slot()) ? Trigger.RIGHT_CLICK : Trigger.HURT).id());
        own.put("cooldown", NEW_COMMAND_COOLDOWN);
        own.put("actions", List.of(command(command)));
        changeList(equipmentId, effects -> effects.add(own));
        return effectId;
    }

    private static Map<String, Object> command(String text) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "command");
        action.put("as", "player");
        action.put("command", text);
        return action;
    }

    public void remove(String equipmentId, String effectId) {
        changeList(equipmentId, effects -> effects.remove(indexOf(effects, effectId)));
    }

    /** 고친 값을 버리고 effects.yml의 값으로 돌린다. */
    public void reset(String equipmentId, String effectId) {
        changeList(equipmentId, effects -> effects.set(indexOf(effects, effectId), effectId));
    }

    /** 이 장비에서만 고친 능력인지. */
    public boolean isOwn(String equipmentId, String effectId) {
        List<?> effects = equipment.source(equipmentId).getList("effects", List.of());
        return effects.get(indexOf(effects, effectId)) instanceof Map<?, ?>;
    }

    /** 능력의 값을 바꾼다. 수치를 바꾸면 effects.yml에 손으로 쓴 설명은 맞지 않으므로 자동 설명으로 바꾼다. */
    public void changeValue(String equipmentId, String effectId, String key, Object value) {
        change(equipmentId, effectId, own -> {
            own.put(key, value);
            if (!key.equals("name") && !key.equals("description")) dropPresetText(own, effectId);
        });
    }

    /**
     * 능력이 하는 일 하나의 값을 바꾼다.
     *
     * @param expected 창에서 고른 것. 채팅으로 답하는 사이에 순서가 바뀌었으면 엉뚱한 것을 고치지 않고 거절한다
     */
    public void changeAction(String equipmentId, String effectId, int index, EffectDef.Action expected, String key, Object value) {
        List<EffectDef.Action> now = equipment.get(equipmentId).effects().stream()
                .filter(effect -> effect.id().equals(effectId)).findFirst().map(EffectDef::actions).orElse(List.of());
        if (index >= now.size() || !now.get(index).equals(expected)) throw new IllegalArgumentException("그사이 능력이 바뀌었습니다. 다시 해 주세요.");
        changeActions(equipmentId, effectId, actions -> {
            Map<Object, Object> action = new LinkedHashMap<>((Map<?, ?>) actions.get(index));
            action.put(key, value);
            actions.set(index, action);
        });
    }

    public void addCommandAction(String equipmentId, String effectId, String text) {
        changeActions(equipmentId, effectId, actions -> actions.add(command(text)));
    }

    public void removeAction(String equipmentId, String effectId, int index) {
        changeActions(equipmentId, effectId, actions -> actions.remove(index));
    }

    private void changeActions(String equipmentId, String effectId, Consumer<List<Object>> change) {
        change(equipmentId, effectId, own -> {
            List<Object> actions = new ArrayList<>((List<?>) own.get("actions"));
            change.accept(actions);
            own.put("actions", actions);
            dropPresetText(own, effectId);
        });
    }

    private void dropPresetText(Map<String, Object> own, String effectId) {
        ConfigurationSection preset = equipment.preset(effectId);
        if (preset != null && preset.getStringList("description").equals(own.get("description"))) own.remove("description");
    }

    private void change(String equipmentId, String effectId, Consumer<Map<String, Object>> change) {
        changeList(equipmentId, effects -> {
            int index = indexOf(effects, effectId);
            Map<String, Object> own = new LinkedHashMap<>();
            if (effects.get(index) instanceof Map<?, ?> existing) {
                existing.forEach((key, value) -> own.put(String.valueOf(key), value));
            } else {
                own.put("id", effectId);
                own.putAll(equipment.preset(effectId).getValues(false));
            }
            change.accept(own);
            effects.set(index, own);
        });
    }

    private void changeList(String equipmentId, Consumer<List<Object>> change) {
        equipment.change(equipmentId, draft -> {
            List<Object> effects = new ArrayList<>(draft.getList("effects", List.of()));
            change.accept(effects);
            draft.set("effects", effects);
        });
    }

    private static int indexOf(List<?> effects, String effectId) {
        for (int i = 0; i < effects.size(); i++) {
            Object id = effects.get(i) instanceof Map<?, ?> own ? own.get("id") : effects.get(i);
            if (effectId.equals(String.valueOf(id))) return i;
        }
        throw new IllegalArgumentException("이 장비에 없는 능력입니다: " + effectId);
    }
}
