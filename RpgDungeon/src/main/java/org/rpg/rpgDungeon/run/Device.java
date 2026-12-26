package org.rpg.rpgDungeon.run;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** 누르는 장치 하나. 맵에 있는 블록이거나 잠시 놓은 블록이다. 빛나게 하거나 글을 띄울 수 있다. */
public final class Device {

    /** 블록보다 조금 커서 겉을 감싼다. */
    private static final float SIZE = 1.04f;

    private final Block block;
    private BlockDisplay shell;
    private TextDisplay label;

    private Device(Block block) {
        this.block = block;
    }

    /**
     * @param look 놓을 블록. null이면 맵에 있는 블록을 그대로 쓰고, 아무것도 없으면 돌을 놓는다
     */
    public static Device place(Arena arena, Location location, Material look) {
        Block block = location.getBlock();
        if (look != null || block.isPassable()) arena.blocks().set(block, look != null ? look : Material.CHISELED_STONE_BRICKS);
        return new Device(block);
    }

    public boolean is(Block other) {
        return block.equals(other);
    }

    public Location center() {
        return block.getLocation().add(0.5, 0.5, 0.5);
    }

    public void light(Material look, Color color) {
        dark();
        shell = block.getWorld().spawn(block.getLocation(), BlockDisplay.class, display -> {
            display.setBlock(look.createBlockData());
            float offset = (1 - SIZE) / 2;
            display.setTransformation(new Transformation(new Vector3f(offset, offset, offset), new AxisAngle4f(), new Vector3f(SIZE, SIZE, SIZE), new AxisAngle4f()));
            display.setPersistent(false);
            display.setGlowing(true);
            display.setGlowColorOverride(color);
            display.setBrightness(new Display.Brightness(15, 15));
        });
    }

    public boolean isLit() {
        return shell != null;
    }

    public void dark() {
        if (shell != null) shell.remove();
        shell = null;
    }

    public void label(String text) {
        if (label == null) {
            label = block.getWorld().spawn(center().add(0, 0.9, 0), TextDisplay.class, display -> {
                display.setBillboard(Display.Billboard.CENTER);
                display.setPersistent(false);
                display.setSeeThrough(true);
            });
        }
        label.setText(text);
    }

    public void sound(Sound sound, float pitch) {
        block.getWorld().playSound(center(), sound, 1, pitch);
    }

    /** 빛과 글을 치운다. 놓은 블록은 던전이 되돌린다. */
    public void remove() {
        dark();
        if (label != null) label.remove();
        label = null;
    }
}
