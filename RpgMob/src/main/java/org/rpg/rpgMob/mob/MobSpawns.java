package org.rpg.rpgMob.mob;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgMob.api.SpawnOptions;
import org.rpg.rpgMob.content.DefinitionStore;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.content.Settings;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.ground.Grounds;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** 살아 있는 RPG 몬스터를 세고, 나올 때 종류와 레벨을 적고 스탯을 맞춘다. */
public final class MobSpawns {

    private final Plugin plugin;
    private final RpgStatApi stats;
    private final DefinitionStore<MobDef> mobs;
    private final Grounds grounds;
    private final Supplier<Settings> settings;
    private final Map<UUID, MobMark> alive = new HashMap<>();
    /** 나왔지만 아직 체력을 채우지 않은 몬스터. */
    private final Set<UUID> unprepared = new HashSet<>();
    private MobEngine engine = MobEngine.NONE;
    /** 다음에 나오는 몬스터 한 마리에 적용할 옵션. 없으면 null. */
    private SpawnOptions options;

    public MobSpawns(Plugin plugin, RpgStatApi stats, DefinitionStore<MobDef> mobs, Grounds grounds, Supplier<Settings> settings) {
        this.plugin = plugin;
        this.stats = stats;
        this.mobs = mobs;
        this.grounds = grounds;
        this.settings = settings;
    }

    public void setEngine(MobEngine engine) {
        this.engine = engine;
    }

    public MobEngine engine() {
        return engine;
    }

    // ==========================================
    // 나오기
    // ==========================================

    /** 자리나 스포너에서 나오려는 몬스터를 내보내도 되는지. 등록하지 않은 몬스터는 막지 않는다. */
    public boolean allows(String id, Location location) {
        MobDef def = mobs.get(id);
        if (def == null) return true;
        if (alive.size() >= settings.get().maxTotalMobs()) return false;
        Ground ground = grounds.at(location);
        return ground == null || def.role().elite() || count(ground.id()) < ground.mobCap(grounds.players(ground));
    }

    /** 등록했고 MythicMobs에도 있는 몬스터인지. */
    public boolean canSpawn(String id) {
        return mobs.get(id) != null && engine.exists(id);
    }

    /** 몬스터가 막 나왔을 때 부른다. 몬스터 플러그인이 체력을 정한 다음 틱에 스탯을 맞춘다. */
    public void spawned(LivingEntity entity, String id, int level) {
        SpawnOptions chosen = options == null ? SpawnOptions.DEFAULT : options;
        options = null; // 이 몬스터가 나오면서 부른 다른 몬스터에는 적용하지 않는다
        if (mobs.get(id) == null) return;
        Ground ground = grounds.at(entity.getLocation());
        MobMark mark = new MobMark(id, Math.max(1, level), chosen.healthMultiplier(), chosen.rewards(), ground == null ? null : ground.id());
        mark.write(entity);
        alive.put(entity.getUniqueId(), mark);
        unprepared.add(entity.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, () -> prepare(entity));
    }

    private void prepare(LivingEntity entity) {
        if (!unprepared.remove(entity.getUniqueId()) || entity.isDead()) return;
        stats.refreshMob(entity);
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) entity.setHealth(health.getValue());
    }

    /** @throws IllegalArgumentException 등록하지 않은 몬스터면 */
    public LivingEntity spawn(String id, Location location, int level, SpawnOptions chosen) {
        if (level < 1) throw new IllegalArgumentException("레벨은 1 이상이어야 합니다: " + level);
        mobs.require(id);
        if (!engine.exists(id)) throw new IllegalArgumentException("MythicMobs에 없는 몬스터입니다: " + id);
        options = chosen;
        try {
            LivingEntity entity = engine.spawn(id, location, level);
            if (entity != null) prepare(entity);
            return entity;
        } finally {
            options = null;
        }
    }

    // ==========================================
    // 살아 있는 몬스터
    // ==========================================

    /** 이미 월드에 있는 몬스터를 다시 센다. 청크를 불러오거나 플러그인을 켤 때 부른다. */
    public void loaded(Entity entity) {
        if (!(entity instanceof LivingEntity living) || living.isDead()) return;
        MobMark mark = MobMark.read(living);
        if (mark == null || mobs.get(mark.id()) == null) return;
        alive.put(living.getUniqueId(), mark);
        stats.refreshMob(living);
    }

    public void forget(UUID entity) {
        alive.remove(entity);
        unprepared.remove(entity);
    }

    /** 설정이 바뀌었거나 몬스터 플러그인이 다시 읽었을 때 모든 몬스터의 스탯을 다시 계산한다. */
    public void refreshAll() {
        for (UUID uuid : List.copyOf(alive.keySet())) {
            if (Bukkit.getEntity(uuid) instanceof LivingEntity entity && !entity.isDead()) stats.refreshMob(entity);
            else forget(uuid);
        }
    }

    public int total() {
        return alive.size();
    }

    /** 이 사냥터에서 나온 일반 몬스터의 수. 정예는 세지 않는다. */
    public int count(String ground) {
        int count = 0;
        for (MobMark mark : alive.values()) {
            MobDef def = mobs.get(mark.id());
            if (ground.equals(mark.ground()) && (def == null || !def.role().elite())) count++;
        }
        return count;
    }
}
