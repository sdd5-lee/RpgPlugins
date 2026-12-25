package org.rpg.rpgHud.view;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.util.RayTraceResult;
import org.rpg.rpgHud.HudSettings;
import org.rpg.rpgHud.draw.HudPainter;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.api.RpgDamageAppliedEvent;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 화면 위에 뜨는 상대의 이름, 체력, 걸린 효과. 바라보는 몬스터가 먼저고, 없으면 마지막으로 싸운 몬스터다. */
public final class TargetHud implements Listener {

    /** 부르는 간격. */
    public static final int PERIOD = 4;
    private static final int SECOND = 20;
    private static final int DEATH_TICKS = SECOND;
    /** 정확히 겨누지 않아도 찾게 넓히는 폭. */
    private static final double AIM_SIZE = 0.3;

    private final RpgStatApi stats;
    private final Screen screen;
    private final Monsters monsters;
    private final Map<UUID, View> views = new HashMap<>();
    private HudSettings settings;
    private long time;

    private static final class View {
        private LivingEntity fought;
        private long foughtUntil;
        private LivingEntity target;
        private long deadUntil;
        private BossBar bar;
        private String title = "";
        private double progress = -1;
    }

    public TargetHud(RpgStatApi stats, Screen screen, Monsters monsters, HudSettings settings) {
        this.stats = stats;
        this.screen = screen;
        this.monsters = monsters;
        this.settings = settings;
    }

    public void configure(HudSettings settings) {
        this.settings = settings;
        if (!settings.targetBar()) clear();
    }

    public void clear() {
        views.values().forEach(TargetHud::hide);
        views.clear();
    }

    public void forget(Player player) {
        View view = views.remove(player.getUniqueId());
        if (view != null) hide(view);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(RpgDamageAppliedEvent event) {
        if (!settings.targetBar() || event.getAttacker() == null) return;
        // 지속 피해나 광역의 추가 피해가 들어올 때마다 상대가 바뀌지 않게 한다
        if (event.getAttacker() instanceof Player player) fought(player, event.getVictim(), event.isTriggerEffects());
        if (event.getVictim() instanceof Player player) fought(player, event.getAttacker(), false);
    }

    /** @param attacked 유저가 직접 때렸으면 true. 아니면 싸우던 상대를 바꾸지 않는다 */
    private void fought(Player player, LivingEntity mob, boolean attacked) {
        if (!monsters.isShown(mob)) return;
        View view = views.computeIfAbsent(player.getUniqueId(), id -> new View());
        boolean busy = view.fought != null && view.fought.isValid() && time < view.foughtUntil;
        if (!attacked && busy && !view.fought.equals(mob)) return;
        view.fought = mob;
        view.foughtUntil = time + (long) settings.targetSeconds() * SECOND;
    }

    public void tick() {
        time += PERIOD;
        if (!settings.targetBar()) return;
        for (Player player : Bukkit.getOnlinePlayers()) update(player, views.computeIfAbsent(player.getUniqueId(), id -> new View()));
    }

    private void update(Player player, View view) {
        LivingEntity next = choose(player, view);
        if (next != null) {
            view.target = next;
            view.deadUntil = time + DEATH_TICKS;
        } else if (view.target == null || !view.target.isDead() || time >= view.deadUntil) {
            view.target = null; // 잡은 순간의 빈 체력바는 잠깐 남긴다
        }
        if (view.target == null) hide(view);
        else show(player, view, view.target);
    }

    private LivingEntity choose(Player player, View view) {
        if (player.isDead()) return null;
        LivingEntity looked = settings.lookRange() == 0 || !monsters.hasRpg() ? null : lookedAt(player);
        if (looked != null) return looked;
        boolean fighting = view.fought != null && time < view.foughtUntil && view.fought.isValid() && view.fought.getWorld().equals(player.getWorld());
        if (!fighting) view.fought = null;
        return view.fought;
    }

    private LivingEntity lookedAt(Player player) {
        RayTraceResult hit = player.getWorld().rayTrace(player.getEyeLocation(), player.getEyeLocation().getDirection(), settings.lookRange(),
                FluidCollisionMode.NEVER, true, AIM_SIZE,
                entity -> entity instanceof LivingEntity living && !living.isDead() && !living.isInvisible() && monsters.isShown(living) && monsters.isRpg(living));
        return hit == null ? null : (LivingEntity) hit.getHitEntity();
    }

    private void show(Player player, View view, LivingEntity target) {
        double max = PlayerHud.maxHealth(target);
        double health = target.isDead() ? 0 : target.getHealth();
        String title = title(player, target, health, max);
        double progress = Math.clamp(health / max, 0, 1);
        BarColor color = monsters.isElite(target) ? BarColor.YELLOW : BarColor.RED;
        if (view.bar == null) {
            view.bar = Bukkit.createBossBar(title, color, BarStyle.SOLID);
            view.bar.setProgress(progress);
            view.bar.addPlayer(player);
        } else {
            // 값이 같아도 패킷을 보내는 메서드라 바뀐 것만 부른다
            if (view.bar.getColor() != color) view.bar.setColor(color);
            if (!title.equals(view.title)) view.bar.setTitle(title);
            if (progress != view.progress) view.bar.setProgress(progress);
        }
        view.title = title;
        view.progress = progress;
    }

    private String title(Player player, LivingEntity target, double health, double max) {
        StringBuilder title = new StringBuilder("§f").append(target.getCustomName() == null ? target.getName() : target.getCustomName())
                .append(" §f").append(PlayerHud.number(health)).append("§7/").append(PlayerHud.number(max));
        List<BuffView> buffs = target.isDead() ? List.of() : stats.getBuffs(target);
        for (BuffView buff : buffs) {
            String icon = screen.icon(player, buff.id(), buff.harmful());
            title.append(' ').append(icon.isEmpty() ? (buff.harmful() ? "§d" : "§a") + buff.displayName() + HudPainter.tier(buff.tier()) : icon);
        }
        return title.toString();
    }

    private static void hide(View view) {
        if (view.bar != null) view.bar.removeAll();
        view.bar = null;
        view.target = null;
    }
}
