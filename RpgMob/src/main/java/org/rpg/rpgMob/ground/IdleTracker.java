package org.rpg.rpgMob.ground;

import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;

/** 이동도 시점 변화도 없는 유저를 찾는다. 1초마다 {@link #check}를 부른다. */
public final class IdleTracker {

    private static final class State {
        private Location location;
        private long activeAt;
    }

    private final Map<UUID, State> states = new HashMap<>();
    private final DoubleSupplier limitSeconds;
    private final LongSupplier clock;

    /** @param clock 지금 시각(나노초) */
    public IdleTracker(DoubleSupplier limitSeconds, LongSupplier clock) {
        this.limitSeconds = limitSeconds;
        this.clock = clock;
    }

    public void check(Player player) {
        Location now = player.getLocation();
        State state = states.computeIfAbsent(player.getUniqueId(), uuid -> new State());
        if (state.location == null || isActive(state.location, now, player)) state.activeAt = clock.getAsLong();
        state.location = now;
    }

    private static boolean isActive(Location before, Location now, Player player) {
        if (before.getYaw() != now.getYaw() || before.getPitch() != now.getPitch()) return true;
        boolean moved = before.getWorld() != now.getWorld() || before.distanceSquared(now) > 0;
        // 물이나 몬스터에 밀리기만 해서는 자리를 지킨 것으로 보지 않는다
        return moved && isPressing(player.getCurrentInput());
    }

    private static boolean isPressing(Input input) {
        return input.isForward() || input.isBackward() || input.isLeft() || input.isRight() || input.isJump();
    }

    public boolean isIdle(Player player) {
        State state = states.get(player.getUniqueId());
        return state != null && clock.getAsLong() - state.activeAt >= limitSeconds.getAsDouble() * 1e9;
    }

    public void forget(Player player) {
        states.remove(player.getUniqueId());
    }
}
