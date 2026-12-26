package org.rpg.rpgDungeon.run;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.content.Boss;

import java.util.List;

/**
 * 완드로 소환한 보스. 던전의 방 대신 소환한 곳의 둘레에서 싸우고, 가까이 온 유저가 저절로 참가한다.
 * 한 번 죽으면 끝이고 다시 나오지 않는다. 보상과 처치 기록은 없다.
 */
public final class FieldBoss extends Arena {

    /** 보스가 움직이고 유저가 참가하는 거리. */
    private static final double RADIUS = 40;
    private static final int CHECK_TICKS = 10;

    private final Boss boss;
    private final Location center;
    private final int players;
    private final BossFight fight;
    private int time;
    private boolean closed;

    FieldBoss(Services services, Boss boss, Location center) {
        super(services);
        this.boss = boss;
        this.center = center.clone();
        updateMembers();
        this.players = Math.max(1, standing().size());
        this.fight = new BossFight(this, boss);
    }

    /** 부르지 못했으면 false. */
    boolean start() {
        return fight.start();
    }

    // ==========================================
    // 매 틱
    // ==========================================

    void tick() {
        time++;
        updateMembers();
        if (time % CHECK_TICKS == 0) checkBounds();
        if (standing().isEmpty() && fight.entity().isValid()) {
            waitAtCenter();
            return;
        }
        if (fight.tick()) clear();
    }

    /** 걷다가 멈춘 몬스터는 잠시 앞으로 미끄러지므로, 기다리는 동안에도 자리를 본다. */
    private void waitAtCenter() {
        boolean first = !fight.isResting();
        if (first) fight.rest();
        if (first || time % CHECK_TICKS == 0 && fight.entity().getLocation().distanceSquared(center) > 1) fight.entity().teleport(center);
    }

    /** 가까이 있는 유저를 모두 넣는다. 크리에이티브와 관전 모드는 보기만 하고 맞지 않는다. */
    private void updateMembers() {
        members.values().removeIf(member -> member.player() == null || !isNear(member.player()));
        for (Player player : center.getWorld().getPlayers()) {
            if (!isNear(player)) continue;
            Member member = members.computeIfAbsent(player.getUniqueId(), id -> new Member(player));
            boolean fights = player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
            member.state = fights ? Member.State.ALIVE : Member.State.OUT;
        }
        updateViewers(bar);
    }

    private boolean isNear(Player player) {
        return !player.isDead() && contains(player.getLocation());
    }

    private void checkBounds() {
        for (LivingEntity mob : mobs.values()) if (mob.isValid() && !contains(mob.getLocation())) mob.teleport(center);
    }

    // ==========================================
    // 끝
    // ==========================================

    private void clear() {
        for (Player player : online()) {
            player.sendTitle("§6" + boss.name(), "§e쓰러뜨렸습니다", 10, 60, 20);
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
        }
        broadcast("§e" + boss.name() + "을(를) 쓰러뜨렸습니다. " + Text.time(time));
        close();
    }

    @Override
    public void fail(String reason) {
        broadcast("§7" + reason);
        close();
    }

    /** 보스와 부하를 없애고 바꾼 것을 되돌린다. */
    void close() {
        if (closed) return;
        closed = true;
        fight.stop();
        mobs.values().forEach(Entity::remove);
        mobs.clear();
        blocks.restore();
        members.clear();
        bar.removeAll();
    }

    boolean isClosed() {
        return closed;
    }

    // ==========================================
    // 싸우는 자리
    // ==========================================

    /** 서버가 꺼지거나 청크가 내려갈 때 저장되면, 싸우는 방법을 모르는 보스가 월드에 남는다. */
    @Override
    public LivingEntity spawn(String mob, Location location, int level, double health) {
        LivingEntity entity = super.spawn(mob, location, level, health);
        if (entity != null) entity.setPersistent(false);
        return entity;
    }

    @Override
    protected String label() {
        return "소환한 보스 " + boss.id();
    }

    @Override
    public BossFight stage() {
        return closed ? null : fight;
    }

    @Override
    public Location center() {
        return center.clone();
    }

    /** 정해 둔 자리가 없으므로 기믹은 모두 가운데 둘레에 놓인다. */
    @Override
    public List<Location> spots(String name) {
        return List.of();
    }

    @Override
    public boolean contains(Location location) {
        return center.getWorld().equals(location.getWorld()) && center.distanceSquared(location) <= RADIUS * RADIUS;
    }

    @Override
    public int players() {
        return players;
    }

    /** 상자가 나오지 않는다. */
    @Override
    public void setChestPlace(Location location) {
    }

    /** 크리에이티브 모드의 운영자도 때릴 수 있게, 붙잡혔거나 물건을 들었는지만 본다. */
    @Override
    public boolean canAct(Player player) {
        return !member(player).held() && !member(player).carrying();
    }

    @Override
    public void broadcast(String message) {
        online().forEach(player -> player.sendMessage(Text.BOSS_PREFIX + message));
    }
}
