package org.rpg.rpgDungeon.run;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.content.Settings;

/** 가운데에 서 있는 환영. 말을 걸면 도전이 시작된다. */
final class Summoner {

    private static final int PARTICLE_TICKS = 10;
    private static final String MANNEQUIN = "{id:\"minecraft:mannequin\",immovable:1b,hide_description:1b}";

    private final Run run;
    private final Settings.Summoner settings;
    private LivingEntity entity;
    private int time;

    Summoner(Run run, Settings.Summoner settings) {
        this.run = run;
        this.settings = settings;
    }

    void appear() {
        vanish();
        Location place = run.center();
        Location home = run.home();
        place.setDirection(home.toVector().subtract(place.toVector()).setY(0));
        entity = spawn(place, settings.entity());
        entity.setPersistent(false);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        entity.setAI(false);
        entity.setCollidable(false);
        entity.setRemoveWhenFarAway(false);
        entity.setGlowing(true);
        entity.setCustomName(settings.name());
        entity.setCustomNameVisible(true);
    }

    /** 마네킹은 이름 아래에 "NPC"가 붙는다. 이를 숨기는 메서드는 Spigot에만 있어서, Paper에서도 되게 데이터로 만든다. */
    private static LivingEntity spawn(Location place, EntityType type) {
        if (type != EntityType.MANNEQUIN) return (LivingEntity) place.getWorld().spawnEntity(place, type);
        return (LivingEntity) Bukkit.getEntityFactory().createEntitySnapshot(MANNEQUIN).createEntity(place);
    }

    void vanish() {
        if (entity == null) return;
        World world = entity.getWorld();
        world.spawnParticle(Particle.REVERSE_PORTAL, entity.getLocation().add(0, 1, 0), 60, 0.3, 0.8, 0.3, 0.1);
        world.playSound(entity.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1, 0.8f);
        entity.remove();
        entity = null;
    }

    boolean isPresent() {
        return entity != null;
    }

    boolean is(Entity other) {
        return entity != null && entity.getUniqueId().equals(other.getUniqueId());
    }

    void speak() {
        for (Player player : run.online()) for (String line : settings.lines()) player.sendMessage(settings.name() + "§f: " + line);
    }

    void tick() {
        if (++time % PARTICLE_TICKS == 0) entity.getWorld().spawnParticle(Particle.ENCHANT, entity.getLocation().add(0, 1.5, 0), 5, 0.4, 0.4, 0.4, 0.2);
    }

    /** 보스가 나오기 직전의 연출. */
    void gather() {
        entity.getWorld().spawnParticle(Particle.REVERSE_PORTAL, entity.getLocation().add(0, 1, 0), 40, 1.2, 1.2, 1.2, 0.05);
    }
}
