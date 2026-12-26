package org.rpg.rpgDungeon.boss.gimmick;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.boss.Ground;
import org.rpg.rpgDungeon.boss.Zone;
import org.rpg.rpgDungeon.content.Gimmick;
import org.rpg.rpgDungeon.look.SpotMark;
import org.rpg.rpgDungeon.run.Member;

import java.util.ArrayList;
import java.util.List;

/** 나르기. 물건을 들고 정한 자리까지 간다. 든 사람은 공격할 수 없고 느려진다. */
final class CarryPlay extends GimmickPlay {

    private static final float SIZE = 0.6f;
    private static final double HAND_HEIGHT = 2.1;
    private static final int SLOW_TICKS = 10;
    private static final double MOVED = 0.4;

    private static final class Load {
        private final BlockDisplay look;
        private final Interaction box;
        /** 들고 있는 사람. 바닥에 있으면 null. */
        private Member carrier;

        private Load(Location place, Material block) {
            look = place.getWorld().spawn(place, BlockDisplay.class, display -> {
                display.setBlock(block.createBlockData());
                display.setTransformation(new Transformation(new Vector3f(-SIZE / 2, 0, -SIZE / 2), new AxisAngle4f(), new Vector3f(SIZE, SIZE, SIZE), new AxisAngle4f()));
                display.setTeleportDuration(2);
                display.setPersistent(false);
                display.setGlowing(true);
                display.setGlowColorOverride(Color.ORANGE);
            });
            box = place.getWorld().spawn(place, Interaction.class, entity -> {
                entity.setInteractionWidth(1.4f);
                entity.setInteractionHeight(1.4f);
                entity.setResponsive(true);
                entity.setPersistent(false);
            });
        }

        private void move(Location place) {
            look.teleport(place);
            box.teleport(place);
        }

        private void remove() {
            look.remove();
            box.remove();
        }
    }

    private final List<Load> loads = new ArrayList<>();
    /** 정한 자리가 없으면 null이고, 움직이는 보스의 발밑이 갖다 놓을 자리다. */
    private Location goal;
    private SpotMark mark;
    private int total;

    CarryPlay(BossFight fight, Gimmick gimmick) {
        super(fight, gimmick, gimmick.time());
    }

    @Override
    public void begin() {
        Material block = gimmick.block() != null ? gimmick.block() : Material.MAGMA_BLOCK;
        for (Location spot : Ground.spots(arena, gimmick.spots(), seats(), gimmick.distance())) loads.add(new Load(spot, block));
        total = loads.size();
        List<Location> goals = arena.spots(gimmick.to());
        goal = goals.isEmpty() ? null : goals.getFirst();
        mark = mark(goal());
    }

    /** 정한 자리가 없으면 보스의 발밑. */
    private Zone goal() {
        return Zone.circle(goal != null ? goal : fight.entity().getLocation(), gimmick.range());
    }

    @Override
    protected void draw() {
        // 바닥의 표시는 옮길 수 없어서, 보스가 움직였으면 새로 놓는다
        if (goal == null && mark.zone().origin().distanceSquared(fight.entity().getLocation()) > MOVED * MOVED) {
            mark.remove();
            mark = mark(goal());
        }
        mark.show(SpotMark.FILLED);
    }

    @Override
    public boolean touch(Player player, Entity entity) {
        Load load = loads.stream().filter(one -> one.carrier == null && one.box.equals(entity)).findFirst().orElse(null);
        if (load == null) return false;
        load.carrier = arena.member(player);
        load.carrier.setCarrying(true);
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 1, 0.8f);
        return true;
    }

    @Override
    protected Result play() {
        for (Load load : List.copyOf(loads)) if (load.carrier != null) carry(load);
        return loads.isEmpty() ? Result.DONE : Result.GOING;
    }

    private void carry(Load load) {
        Member carrier = load.carrier;
        Player player = carrier.player();
        if (!carrier.standing() || arena.member(carrier.id()) == null) {
            drop(load);
            load.move(Ground.findOr(arena, load.look.getLocation(), arena.center()));
            return;
        }
        load.move(player.getLocation().add(0, HAND_HEIGHT, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, SLOW_TICKS, 0, false, false));
        if (!goal().contains(player.getLocation())) return;
        drop(load);
        load.remove();
        loads.remove(load);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.7f, 1.4f);
    }

    private static void drop(Load load) {
        load.carrier.setCarrying(false);
        load.carrier = null;
    }

    @Override
    public void end() {
        for (Load load : loads) {
            if (load.carrier != null) drop(load);
            load.remove();
        }
        loads.clear();
        mark.remove();
    }

    @Override
    protected String state() {
        return "나른 것 " + (total - loads.size()) + "/" + total;
    }

    @Override
    public String help() {
        return total + "개. " + super.help();
    }
}
