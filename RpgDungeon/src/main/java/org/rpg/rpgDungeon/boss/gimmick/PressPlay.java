package org.rpg.rpgDungeon.boss.gimmick;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.boss.Ground;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.run.Device;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 동시에 누르기. 떨어진 장치를 서로 다른 사람이 짧은 시간 안에 모두 누른다. */
final class PressPlay extends GimmickPlay {

    private List<Device> devices = List.of();
    /** 누른 장치와 누른 사람. */
    private final Map<Device, UUID> pressed = new HashMap<>();
    /** 처음 누른 뒤 지난 시간. */
    private int since;

    PressPlay(BossFight fight, Gimmick gimmick) {
        super(fight, gimmick, gimmick.time());
    }

    @Override
    public void begin() {
        devices = Ground.spots(arena, gimmick.spots(), seats(), gimmick.distance()).stream().map(spot -> Device.place(arena, spot, gimmick.block())).toList();
        reset();
    }

    private void reset() {
        pressed.clear();
        since = 0;
        devices.forEach(device -> device.light(Material.GOLD_BLOCK, Color.YELLOW));
    }

    @Override
    public boolean click(Player player, Block block) {
        Device device = devices.stream().filter(one -> one.is(block)).findFirst().orElse(null);
        if (device == null || isWarning()) return device != null;
        if (pressed.containsKey(device) || pressed.containsValue(player.getUniqueId())) return true;
        pressed.put(device, player.getUniqueId());
        device.light(Material.EMERALD_BLOCK, Color.LIME);
        device.sound(Sound.BLOCK_LEVER_CLICK, 1.4f);
        return true;
    }

    private int needed() {
        return Math.min(devices.size(), seats());
    }

    @Override
    protected Result play() {
        if (pressed.isEmpty()) return Result.GOING;
        if (pressed.size() >= needed()) return Result.DONE;
        if (++since > gimmick.within()) {
            devices.getFirst().sound(Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f);
            reset();
        }
        return Result.GOING;
    }

    @Override
    public void end() {
        devices.forEach(Device::remove);
        arena.blocks().restore();
    }

    @Override
    protected String state() {
        return "장치 " + pressed.size() + "/" + needed();
    }

    @Override
    public String help() {
        return "장치 " + needed() + "개. " + super.help();
    }
}
