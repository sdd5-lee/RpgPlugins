package org.rpg.rpgQuest.talk;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Npc;
import org.rpg.rpgQuest.content.Spot;
import org.rpg.rpgQuest.edit.Editor;
import org.rpg.rpgQuest.player.Players;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 인물을 맵에 세우고, 우클릭하면 대화를 연다.
 * 월드 파일에 저장하지 않고 청크가 열려 있을 때마다 다시 세우므로, 서버가 갑자기 꺼져도 둘이 되지 않는다.
 */
public final class NpcService implements Listener {

    /** 바뀌면 다시 세워야 하는 것. */
    private record Look(String name, String skin, Spot at, boolean secret) {
        private static Look of(Npc npc) {
            return new Look(npc.name(), npc.skin(), npc.at(), npc.visible() != null);
        }
    }

    private record Standing(Look look, LivingEntity entity) {
    }

    private final Plugin plugin;
    private final Content content;
    private final Players players;
    private final TalkService talks;
    private final BiConsumer<Player, String> openEditor;
    private final Map<String, Standing> standing = new HashMap<>();
    private boolean spawning;

    /** @param openEditor 관리자가 웅크리고 우클릭했을 때 고치는 창을 연다 */
    public NpcService(Plugin plugin, Content content, Players players, TalkService talks, BiConsumer<Player, String> openEditor) {
        this.plugin = plugin;
        this.content = content;
        this.players = players;
        this.talks = talks;
        this.openEditor = openEditor;
    }

    /** 1초마다 부른다. 바뀌거나 사라진 인물만 다시 세운다. */
    public void tick() {
        standing.entrySet().removeIf(entry -> {
            Npc npc = content.npcs().get(entry.getKey());
            Standing now = entry.getValue();
            if (npc != null && now.look().equals(Look.of(npc)) && now.entity().isValid()) return false;
            now.entity().remove();
            return true;
        });
        for (Npc npc : content.npcs().all()) {
            if (npc.at() == null || standing.containsKey(npc.id())) continue;
            Location place = npc.at().toLocation();
            if (place == null || !place.getWorld().isChunkLoaded(place.getBlockX() >> 4, place.getBlockZ() >> 4)) continue;
            standing.put(npc.id(), new Standing(Look.of(npc), spawn(npc, place)));
        }
    }

    private LivingEntity spawn(Npc npc, Location place) {
        // 이름 아래의 "NPC"를 숨기는 메서드와 스킨을 정하는 메서드가 Spigot과 Paper에서 서로 달라서, 둘 다 되게 데이터로 만든다
        String profile = npc.skin() == null ? "" : ",profile:{name:\"" + npc.skin() + "\"}";
        LivingEntity entity;
        spawning = true;
        try {
            entity = (LivingEntity) Bukkit.getEntityFactory()
                    .createEntitySnapshot("{id:\"minecraft:mannequin\",immovable:1b,hide_description:1b" + profile + "}").createEntity(place);
        } finally {
            spawning = false;
        }
        entity.setRotation(place.getYaw(), place.getPitch()); // createEntity는 자리만 맞추고 보는 쪽은 버린다
        entity.setMetadata("NPC", new FixedMetadataValue(plugin, true)); // WorldGuard로 보호한 마을에서도 유저가 우클릭할 수 있게 하는 표시
        entity.setPersistent(false);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        entity.setGravity(false);
        entity.setCollidable(false);
        entity.setRemoveWhenFarAway(false);
        entity.setCustomName(npc.name());
        entity.setCustomNameVisible(true);
        entity.setVisibleByDefault(npc.visible() == null);
        return entity;
    }

    /** 1초마다 부른다. 보이는 조건이 있는 인물을 그 유저에게만 보여 준다. */
    public void tick(Player player) {
        standing.forEach((id, now) -> {
            Npc npc = content.npcs().get(id);
            if (npc == null || npc.visible() == null) return;
            boolean visible = npc.visible().isMet(player);
            if (visible == player.canSee(now.entity())) return;
            if (visible) player.showEntity(plugin, now.entity());
            else player.hideEntity(plugin, now.entity());
        });
    }

    public void removeAll() {
        standing.values().forEach(now -> now.entity().remove());
        standing.clear();
    }

    /** 세워 둔 인물이 아니면 null. */
    private String idOf(Entity entity) {
        for (Map.Entry<String, Standing> entry : standing.entrySet()) {
            if (entry.getValue().entity().getUniqueId().equals(entity.getUniqueId())) return entry.getKey();
        }
        return null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        String id = idOf(event.getRightClicked());
        if (id == null) return;
        event.setCancelled(true); // 손에 든 이름표를 붙이는 것을 막는다
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !players.isLoaded(player)) return;
        if (player.isSneaking() && player.hasPermission(Editor.PERMISSION)) openEditor.accept(player, id);
        else talks.click(player, id);
    }

    /** 몬스터가 나오지 않게 막아 둔 마을(WorldGuard의 mob-spawning 등)에도 인물은 서야 한다. */
    @EventHandler(priority = EventPriority.HIGHEST) // 이미 취소된 것을 되돌리므로 ignoreCancelled를 쓰지 않는다
    public void onSpawn(CreatureSpawnEvent event) {
        if (spawning) event.setCancelled(false);
    }

    /** 크리에이티브 유저는 무적인 것도 때릴 수 있다. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (idOf(event.getEntity()) != null) event.setCancelled(true);
    }
}
