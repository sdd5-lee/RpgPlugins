package org.rpg.rpgMob.mythic;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.mobs.entities.SpawnReason;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import io.lumine.mythic.api.skills.placeholders.PlaceholderInt;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import io.lumine.mythic.bukkit.events.MythicMobPreSpawnEvent;
import io.lumine.mythic.bukkit.events.MythicMobSpawnEvent;
import io.lumine.mythic.bukkit.events.MythicReloadedEvent;
import io.lumine.mythic.bukkit.events.MythicSkillEvent;
import io.lumine.mythic.core.mobs.ActiveMob;
import io.lumine.mythic.core.spawning.spawners.MythicSpawner;
import io.lumine.mythic.core.spawning.spawners.SpawnerManager;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgMob.mob.MobEngine;
import org.rpg.rpgMob.mob.MobMark;
import org.rpg.rpgMob.mob.MobSpawns;
import org.rpg.rpgMob.skill.MobActions;
import org.rpg.rpgStat.api.DamageKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** MythicMobs의 몬스터와 스포너를 쓰고, 우리 스킬 부품을 등록한다. MythicMobs가 있을 때만 불러온다. */
public final class MythicEngine implements MobEngine, Listener {

    /** 우리가 만든 스포너의 이름 앞부분. */
    private static final String SPAWNER_PREFIX = "rpgmob_";
    private static final double SPAWN_RADIUS = 6;
    private static final double SPAWN_RADIUS_Y = 2;
    /** 유저가 이 안에 있을 때만 나온다. */
    private static final double ACTIVATION_RANGE = 48;
    private static final double LEASH_RANGE = 40;

    private final Plugin plugin;
    private final MobSpawns spawns;
    private final MobActions actions;
    private int registered;

    public MythicEngine(Plugin plugin, MobSpawns spawns, MobActions actions) {
        this.plugin = plugin;
        this.spawns = spawns;
        this.actions = actions;
    }

    /** 지금까지 MythicMobs 파일에서 읽은 우리 부품의 수. */
    public int registered() {
        return registered;
    }

    // ==========================================
    // 몬스터가 나올 때
    // ==========================================

    @EventHandler(ignoreCancelled = true)
    public void onPreSpawn(MythicMobPreSpawnEvent event) {
        if (event.getSpawnReason() != SpawnReason.SPAWNER) return;
        if (!spawns.allowSpawner(event.getMobType().getInternalName(), event.getLocation())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(MythicMobSpawnEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        spawns.spawned(entity, event.getMobType().getInternalName(), (int) Math.round(event.getMobLevel()));
    }

    /** 다시 읽으면 MythicMobs가 몬스터의 무적 시간 같은 값을 자기 설정으로 되돌린다. */
    @EventHandler
    public void onReload(MythicReloadedEvent event) {
        Bukkit.getScheduler().runTask(plugin, spawns::refreshAll);
    }

    // ==========================================
    // 스킬
    // ==========================================

    /** 침묵이나 기절에 걸린 RPG 몬스터는 MythicMobs 스킬도 쓰지 못한다. */
    @EventHandler(ignoreCancelled = true)
    public void onSkill(MythicSkillEvent event) {
        if (!Bukkit.isPrimaryThread()) return; // 스탯은 메인 스레드에서만 볼 수 있다
        LivingEntity caster = casterOf(event.getSkillMetadata());
        if (caster != null && MobMark.read(caster) != null && !actions.canCast(caster)) event.setCancelled(true);
    }

    @EventHandler
    public void onMechanicLoad(MythicMechanicLoadEvent event) {
        Action action = action(event.getMechanicName(), event.getConfig());
        if (action == null) return;
        registered++;
        event.register(new ActionMechanic(action));
    }

    @FunctionalInterface
    private interface Action {
        void run(LivingEntity caster, List<LivingEntity> targets);
    }

    private Action action(String name, MythicLineConfig config) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "rpgmobdamage" -> {
                double damage = config.getDouble("damage", 1);
                DamageKind kind = kind(config);
                yield (caster, targets) -> actions.damage(caster, targets, kind, damage);
            }
            case "rpgmobbuff" -> {
                MobActions.Buff buff = buff(config);
                yield (caster, targets) -> actions.buff(caster, targets, buff);
            }
            case "rpgmobheal" -> {
                double percent = config.getDouble("percent", 10);
                yield (caster, targets) -> actions.heal(caster, percent);
            }
            case "rpgmobburst" -> {
                MobActions.Burst burst = new MobActions.Burst(config.getDouble("radius", 3), config.getInteger("warn", 30),
                        config.getDouble("damage", 1), kind(config), buff(config), config.getInteger("linger", 0), color(config));
                yield (caster, targets) -> targets.forEach(target -> actions.burst(caster, target.getLocation(), burst));
            }
            default -> null;
        };
    }

    private static DamageKind kind(MythicLineConfig config) {
        String text = config.getString("kind", DamageKind.PHYSICAL.id());
        DamageKind kind = DamageKind.find(text);
        if (kind == null) throw new IllegalArgumentException("kind에는 physical이나 magic을 씁니다: " + text);
        return kind;
    }

    private static MobActions.Buff buff(MythicLineConfig config) {
        return new MobActions.Buff(config.getString("id", null), config.getInteger("tier", 1), config.getInteger("time", 0));
    }

    private static Color color(MythicLineConfig config) {
        String text = config.getString("color", "FF3030");
        try {
            return Color.fromRGB(Integer.parseInt(text, 16));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("color에는 7CFF5A 같은 여섯 자리 색을 씁니다: " + text);
        }
    }

    private static LivingEntity casterOf(SkillMetadata metadata) {
        SkillCaster caster = metadata.getCaster();
        if (caster == null || caster.getEntity() == null) return null;
        return caster.getEntity().getBukkitEntity() instanceof LivingEntity living ? living : null;
    }

    private final class ActionMechanic implements INoTargetSkill {

        private final Action action;

        private ActionMechanic(Action action) {
            this.action = action;
        }

        @Override
        public ThreadSafetyLevel getThreadSafetyLevel() {
            return ThreadSafetyLevel.SYNC_ONLY;
        }

        @Override
        public SkillResult cast(SkillMetadata metadata) {
            LivingEntity caster = casterOf(metadata);
            if (caster == null || !actions.canCast(caster)) return SkillResult.CONDITION_FAILED;
            List<LivingEntity> targets = new ArrayList<>();
            if (metadata.getEntityTargets() != null) {
                for (AbstractEntity target : metadata.getEntityTargets()) {
                    if (target.getBukkitEntity() instanceof LivingEntity living) targets.add(living);
                }
            }
            action.run(caster, targets);
            return SkillResult.SUCCESS;
        }
    }

    // ==========================================
    // 몬스터와 스포너
    // ==========================================

    @Override
    public boolean exists(String mob) {
        return MythicBukkit.inst().getMobManager().getMythicMob(mob).isPresent();
    }

    @Override
    public Set<String> names() {
        return new TreeSet<>(MythicBukkit.inst().getMobManager().getMobNames());
    }

    @Override
    public LivingEntity spawn(String mob, Location location, int level) {
        ActiveMob spawned = MythicBukkit.inst().getMobManager().spawnMob(mob, location, level);
        if (spawned == null || spawned.getEntity() == null) return null;
        Entity entity = spawned.getEntity().getBukkitEntity();
        return entity instanceof LivingEntity living ? living : null;
    }

    private static SpawnerManager spawners() {
        return MythicBukkit.inst().getSpawnerManager();
    }

    @Override
    public String createSpawner(String ground, String mob, Location location, int max, int minLevel, int maxLevel, int cooldownSeconds) {
        if (!exists(mob)) throw new IllegalArgumentException("MythicMobs에 없는 몬스터입니다: " + mob);
        int number = 1;
        while (spawners().getSpawnerByName(SPAWNER_PREFIX + ground + "_" + number) != null) number++;
        String name = SPAWNER_PREFIX + ground + "_" + number;
        MythicSpawner spawner = spawners().createSpawner(name, location, mob);
        if (spawner == null) throw new IllegalArgumentException("MythicMobs가 스포너를 만들지 못했습니다: " + name);
        spawner.setGroup(SPAWNER_PREFIX + ground);
        spawner.setMaxMobs(PlaceholderInt.of(String.valueOf(max)));
        spawner.setMobLevel(PlaceholderInt.of(minLevel == maxLevel ? String.valueOf(minLevel) : minLevel + "to" + maxLevel));
        spawner.setCooldownSeconds(cooldownSeconds);
        spawner.setRemainingCooldownSeconds(0); // 만든 순간부터 쿨타임을 세므로, 쿨타임이 긴 정예가 한참 뒤에 처음 나온다
        spawner.setSpawnRadius(SPAWN_RADIUS);
        spawner.setSpawnRadiusY(SPAWN_RADIUS_Y);
        spawner.setActivationRange(ACTIVATION_RANGE);
        spawner.setLeashRange(LEASH_RANGE);
        return name;
    }

    @Override
    public List<SpawnPoint> spawners(String ground) {
        return spawners().getSpawnersByGroup(SPAWNER_PREFIX + ground).stream()
                .map(spawner -> new SpawnPoint(spawner.getName(), spawner.getTypeName(),
                        spawner.getLocation().getBlockX() + ", " + spawner.getLocation().getBlockY() + ", " + spawner.getLocation().getBlockZ(),
                        spawner.getNumberOfMobs(), spawner.getMaxMobs().serialize()))
                .toList();
    }

    @Override
    public boolean removeSpawner(String name) {
        if (!name.startsWith(SPAWNER_PREFIX)) return false;
        MythicSpawner spawner = spawners().getSpawnerByName(name);
        return spawner != null && spawners().removeSpawner(spawner);
    }
}
