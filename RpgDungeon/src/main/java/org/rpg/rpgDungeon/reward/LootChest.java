package org.rpg.rpgDungeon.reward;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.rpg.rpgDungeon.content.Settings;
import org.rpg.rpgDungeon.run.Services;
import org.rpg.rpgDungeon.run.Text;
import org.rpg.rpgItem.api.Grade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 보스가 쓰러진 자리의 큰 상자. 각자 자기 몫을 까고, 나온 아이템은 자기만 보고 줍는다.
 * 까지 않았거나 줍지 않은 것은 보관함으로 간다.
 */
public final class LootChest {

    private static final float SIZE = 2.5f;
    private static final int BEAM_TICKS = 200;
    private static final int BEAM_GAP = 5;
    private static final int PICKUP_DELAY = 20;

    /** 바닥에 나온 아이템. */
    private record Dropped(Item item, UUID owner, boolean beam) {
    }

    private final Services services;
    private final Settings.Rewards settings;
    private final String origin;
    private final Location place;
    private final Map<UUID, List<ItemStack>> contents = new HashMap<>();
    private final List<Dropped> dropped = new ArrayList<>();
    private BlockDisplay look;
    private Interaction box;
    private int time;
    private boolean closed;

    /** @param origin 보관함에 보여 줄 받은 곳 */
    public LootChest(Services services, Settings.Rewards settings, String origin, Location place) {
        this.services = services;
        this.settings = settings;
        this.origin = origin;
        this.place = place.clone();
        this.place.setYaw(0);
        this.place.setPitch(0);
    }

    /** 자기 몫을 넣는다. 이미 닫혔으면 보관함으로 보낸다. */
    void put(Player player, List<ItemStack> items) {
        if (items.isEmpty()) return;
        if (closed) {
            services.core().storeItems(player.getUniqueId(), items, origin);
            return;
        }
        contents.computeIfAbsent(player.getUniqueId(), id -> new ArrayList<>()).addAll(items);
        if (look == null) appear();
    }

    private void appear() {
        look = place.getWorld().spawn(place, BlockDisplay.class, display -> {
            display.setBlock(Material.CHEST.createBlockData());
            display.setTransformation(new Transformation(new Vector3f(-SIZE / 2, 0, -SIZE / 2), new AxisAngle4f(), new Vector3f(SIZE, SIZE, SIZE), new AxisAngle4f()));
            display.setPersistent(false);
            display.setGlowing(true);
            display.setGlowColorOverride(Color.YELLOW);
        });
        box = place.getWorld().spawn(place, Interaction.class, entity -> {
            entity.setInteractionWidth(SIZE);
            entity.setInteractionHeight(SIZE);
            entity.setResponsive(true);
            entity.setPersistent(false);
        });
        place.getWorld().playSound(place, Sound.BLOCK_ENDER_CHEST_OPEN, 1, 0.7f);
    }

    /** @return 이 상자를 눌렀으면 true */
    public boolean click(Player player, Entity entity) {
        if (box == null || !box.equals(entity)) return false;
        List<ItemStack> items = contents.remove(player.getUniqueId()); // 빼고 나서 주므로 여러 번 때려도 한 번만 나온다
        if (items == null) {
            services.core().sendNotice(player, Text.PREFIX + "§7상자에 받을 것이 없습니다.");
            return true;
        }
        place.getWorld().playSound(place, Sound.BLOCK_CHEST_OPEN, 1, 1);
        place.getWorld().spawnParticle(Particle.FIREWORK, place.clone().add(0, SIZE, 0), 30, 0.5, 0.3, 0.5, 0.15);
        items.forEach(item -> drop(player, item));
        return true;
    }

    private void drop(Player player, ItemStack stack) {
        Grade grade = services.items().getGrade(stack);
        boolean rare = grade != null && grade.compareTo(settings.announce()) >= 0;
        Item item = place.getWorld().dropItem(place.clone().add(0, SIZE, 0), stack, entity -> {
            entity.setVisibleByDefault(false);
            entity.setOwner(player.getUniqueId());
            entity.setPickupDelay(PICKUP_DELAY);
            entity.setUnlimitedLifetime(true);
            entity.setPersistent(false);
            entity.setInvulnerable(true);
            entity.setCustomName(nameOf(stack));
            entity.setCustomNameVisible(true);
        });
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.PI * 2);
        item.setVelocity(new Vector(Math.cos(angle) * 0.2, 0.3, Math.sin(angle) * 0.2));
        player.showEntity(services.plugin(), item);
        dropped.add(new Dropped(item, player.getUniqueId(), rare));
        if (rare) {
            Bukkit.broadcastMessage(Text.PREFIX + "§e" + player.getName() + "§f님이 " + origin + "에서 " + nameOf(stack) + "§f을(를) 얻었습니다!");
            place.getWorld().playSound(place, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1.2f);
        }
    }

    private static String nameOf(ItemStack stack) {
        String name = stack.getItemMeta() != null && stack.getItemMeta().hasDisplayName() ? stack.getItemMeta().getDisplayName() : stack.getType().name();
        return stack.getAmount() > 1 ? name + " §7x" + stack.getAmount() : name;
    }

    /** 매 틱 부른다. 시간이 다 되어 닫았으면 false. */
    public boolean tick() {
        if (time++ >= settings.lootTime()) {
            close();
            return false;
        }
        dropped.removeIf(drop -> !drop.item().isValid());
        if (time > BEAM_TICKS || time % BEAM_GAP != 0) return true;
        for (Dropped drop : dropped) if (drop.beam()) beam(drop.item().getLocation());
        return true;
    }

    private static void beam(Location location) {
        for (int i = 0; i < 12; i++) location.getWorld().spawnParticle(Particle.END_ROD, location.clone().add(0, i * 0.7, 0), 1, 0, 0, 0, 0);
    }

    /** 나가는 사람의 몫을 보관함에 넣는다. */
    public void leave(UUID player) {
        List<ItemStack> left = new ArrayList<>();
        List<ItemStack> unopened = contents.remove(player);
        if (unopened != null) left.addAll(unopened);
        for (Dropped drop : List.copyOf(dropped)) {
            if (!drop.owner().equals(player)) continue;
            if (drop.item().isValid()) left.add(drop.item().getItemStack());
            drop.item().remove();
            dropped.remove(drop);
        }
        if (left.isEmpty()) return;
        services.core().storeItems(player, left, origin);
        Player online = Bukkit.getPlayer(player);
        if (online != null) online.sendMessage(Text.PREFIX + "받지 않은 아이템을 보관함에 넣었습니다. §7/보관함");
    }

    public void close() {
        closed = true;
        for (UUID player : List.copyOf(contents.keySet())) leave(player);
        for (Dropped drop : List.copyOf(dropped)) leave(drop.owner());
        if (look != null) look.remove();
        if (box != null) box.remove();
    }
}
