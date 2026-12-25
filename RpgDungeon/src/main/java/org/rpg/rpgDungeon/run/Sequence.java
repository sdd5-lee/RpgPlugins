package org.rpg.rpgDungeon.run;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 장치가 차례로 빛나고, 그 순서대로 누르는 놀이. */
public final class Sequence {

    public enum Answer {
        /** 장치가 아니거나 아직 보여 주는 중이다. */
        NONE,
        RIGHT,
        WRONG,
        /** 끝까지 맞혔다. */
        DONE
    }

    private static final int LIGHT_TICKS = 12;
    private static final int GAP_TICKS = 6;
    private static final int STEP_TICKS = LIGHT_TICKS + GAP_TICKS;
    /** 보여 주기 전에 쉬는 시간. */
    private static final int REST_TICKS = 20;
    /** 누른 것이 맞았는지 보여 주는 시간. 쉬는 시간보다 짧아야 한다. */
    private static final int ANSWER_TICKS = 10;

    private final List<Device> devices;
    private List<Device> order = List.of();
    private int time;
    private int next;
    private Device pressed;
    private int pressedLeft;

    public Sequence(List<Device> devices) {
        this.devices = devices;
    }

    /** 순서를 새로 정하고 처음부터 보여 준다. */
    public void restart(int length) {
        devices.stream().filter(device -> device != pressed).forEach(Device::dark);
        order = shuffle(length);
        time = -REST_TICKS;
        next = 0;
    }

    private List<Device> shuffle(int length) {
        List<Device> result = new ArrayList<>(devices);
        Collections.shuffle(result);
        if (length <= devices.size()) return List.copyOf(result.subList(0, length));
        // 장치보다 길면 같은 것이 다시 나올 수 있지만, 이어서 두 번 나오지는 않는다
        while (result.size() < length) {
            Device device = devices.get(ThreadLocalRandom.current().nextInt(devices.size()));
            if (devices.size() == 1 || device != result.getLast()) result.add(device);
        }
        return List.copyOf(result);
    }

    public boolean isShowing() {
        return time < order.size() * STEP_TICKS;
    }

    /** 매 틱 부른다. */
    public void tick() {
        if (time >= 0 && isShowing()) {
            Device device = order.get(time / STEP_TICKS);
            if (time % STEP_TICKS == 0) {
                device.light(Material.SEA_LANTERN, Color.YELLOW);
                device.sound(Sound.BLOCK_NOTE_BLOCK_BELL, pitch(device));
            } else if (time % STEP_TICKS == LIGHT_TICKS) {
                device.dark();
            }
        } else if (pressed != null && --pressedLeft <= 0) {
            pressed.dark();
            pressed = null;
        }
        time++;
    }

    public Answer press(Block block) {
        Device device = devices.stream().filter(one -> one.is(block)).findFirst().orElse(null);
        if (device == null || isShowing()) return Answer.NONE;
        if (pressed != null) pressed.dark();
        pressed = device;
        pressedLeft = ANSWER_TICKS;
        if (device != order.get(next)) {
            device.light(Material.REDSTONE_BLOCK, Color.RED);
            device.sound(Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f);
            return Answer.WRONG;
        }
        device.light(Material.EMERALD_BLOCK, Color.LIME);
        device.sound(Sound.BLOCK_NOTE_BLOCK_BELL, pitch(device));
        return ++next == order.size() ? Answer.DONE : Answer.RIGHT;
    }

    private float pitch(Device device) {
        return 0.6f + 1.2f * devices.indexOf(device) / devices.size();
    }

    /** 예: "2/4" */
    public String status() {
        return isShowing() ? "순서를 보세요" : next + "/" + order.size();
    }
}
