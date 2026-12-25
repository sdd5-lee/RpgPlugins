package org.rpg.rpgHud.view;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgHud.HudSettings;
import org.rpg.rpgHud.draw.HudPainter;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 맞은 몬스터의 머리 위에 뜨는 체력바. 리소스팩의 그림이라서 받은 유저에게만 보인다.
 * 몬스터에 태우면 몬스터가 순간이동하지 못하므로, 따로 띄워서 따라다니게 한다.
 */
public final class MonsterBars implements Listener {

    /** 부르는 간격. */
    public static final int PERIOD = 2;
    private static final int SECOND = 20;
    /** 죽은 뒤 빈 체력바를 보여 주는 시간. */
    private static final int DEATH_TICKS = 10;
    /** 머리에서 띄우는 높이. 이름표 바로 위다. 더 낮으면 투구나 큰 머리에 가려진다. */
    private static final double GAP = 0.55;
    /** 보이는 거리. 1이 64칸쯤이다. */
    private static final float VIEW_RANGE = 0.5f;

    private final Plugin plugin;
    private final Screen screen;
    private final Monsters monsters;
    private final Map<UUID, Bar> bars = new HashMap<>();
    private HudSettings settings;
    private long time;

    private static final class Bar {
        private final LivingEntity mob;
        private final boolean elite;
        private final TextDisplay display;
        private final HealthTrail trail;
        private String text = "";
        private long until;
        private boolean dead;

        private Bar(LivingEntity mob, boolean elite, TextDisplay display, double ratio) {
            this.mob = mob;
            this.elite = elite;
            this.display = display;
            this.trail = new HealthTrail(ratio);
        }
    }

    public MonsterBars(Plugin plugin, Screen screen, Monsters monsters, HudSettings settings) {
        this.plugin = plugin;
        this.screen = screen;
        this.monsters = monsters;
        this.settings = settings;
    }

    public void configure(HudSettings settings) {
        this.settings = settings;
        if (!settings.monsterBar()) clear();
    }

    public void clear() {
        bars.values().forEach(bar -> bar.display.remove());
        bars.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(RpgDamageAppliedEvent event) {
        LivingEntity mob = event.getVictim();
        if (!settings.monsterBar() || !monsters.isShown(mob)) return;
        Bar bar = bars.get(mob.getUniqueId());
        if (bar == null) {
            if (!mob.isValid() || watchers(mob).isEmpty()) return;
            // 이 이벤트는 체력이 깎인 뒤에 올 수도 있어서, 받은 피해를 더해 맞기 전부터 보여 준다
            double before = Math.min(1, (mob.getHealth() + event.getDamage()) / PlayerHud.maxHealth(mob));
            bar = new Bar(mob, monsters.isElite(mob), spawn(mob), before);
            bars.put(mob.getUniqueId(), bar);
        }
        bar.until = time + (long) settings.monsterBarSeconds() * SECOND;
    }

    private TextDisplay spawn(LivingEntity mob) {
        return mob.getWorld().spawn(place(mob), TextDisplay.class, display -> {
            display.setPersistent(false);
            display.setVisibleByDefault(false);
            display.setBillboard(Display.Billboard.CENTER);
            display.setBackgroundColor(Color.fromARGB(0));
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTeleportDuration(PERIOD + 1);
            display.setViewRange(VIEW_RANGE);
        });
    }

    private static Location place(LivingEntity mob) {
        Location place = mob.getLocation().add(0, mob.getHeight() + GAP, 0);
        place.setYaw(0);
        place.setPitch(0);
        return place;
    }

    private Collection<Player> watchers(LivingEntity mob) {
        return mob.getWorld().getPlayers().stream().filter(screen::hasPack).toList();
    }

    public void tick() {
        time += PERIOD;
        for (Bar bar : List.copyOf(bars.values())) {
            if (!bar.dead && bar.mob.isDead()) {
                bar.dead = true;
                bar.until = time + DEATH_TICKS;
            }
            boolean gone = !bar.dead && !bar.mob.isValid();
            if (gone || time >= bar.until || !bar.display.isValid() || !bar.mob.getWorld().equals(bar.display.getWorld())) {
                bar.display.remove();
                bars.remove(bar.mob.getUniqueId());
                continue;
            }
            update(bar);
        }
    }

    private void update(Bar bar) {
        bar.trail.update(bar.dead ? 0 : Math.clamp(bar.mob.getHealth() / PlayerHud.maxHealth(bar.mob), 0, 1));
        String text = screen.monsterBar(bar.elite, width(bar.trail.fill()), width(bar.trail.trail()));
        if (!text.equals(bar.text)) {
            bar.text = text;
            bar.display.setText(text);
        }
        if (!bar.dead) {
            Location place = place(bar.mob);
            if (!place.equals(bar.display.getLocation())) bar.display.teleport(place);
        }
        for (Player player : watchers(bar.mob)) {
            if (!player.canSee(bar.display)) player.showEntity(plugin, bar.display);
        }
    }

    private static int width(double ratio) {
        return (int) Math.ceil(ratio * HudPainter.MONSTER_WIDTH - 1e-6);
    }
}
