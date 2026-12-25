package org.rpg.rpgMob.mob;

import org.bukkit.Bukkit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;

/** 몬스터를 처음 때린 사람을 기억한다. 주인이 다시 때리는 동안에는 바뀌지 않는다. */
public final class Owners {

    private static final class Claim {
        private UUID owner;
        private long until;
        private UUID lastHitter;
    }

    private final Map<UUID, Claim> claims = new HashMap<>();
    private final DoubleSupplier seconds;
    private final LongSupplier clock;

    /** @param clock 지금 시각(나노초) */
    public Owners(DoubleSupplier seconds, LongSupplier clock) {
        this.seconds = seconds;
        this.clock = clock;
    }

    public void hit(UUID mob, UUID player) {
        Claim claim = claims.computeIfAbsent(mob, uuid -> new Claim());
        claim.lastHitter = player;
        if (!player.equals(claim.owner) && isValid(claim)) return;
        claim.owner = player;
        claim.until = clock.getAsLong() + (long) (seconds.getAsDouble() * 1e9);
    }

    private boolean isValid(Claim claim) {
        return claim.owner != null && claim.until - clock.getAsLong() > 0 && Bukkit.getPlayer(claim.owner) != null;
    }

    /** 기억이 지워졌거나 접속을 끊었으면 null. */
    public UUID owner(UUID mob) {
        Claim claim = claims.get(mob);
        return claim != null && isValid(claim) ? claim.owner : null;
    }

    /** 마지막으로 때린 유저. 없으면 null. */
    public UUID lastHitter(UUID mob) {
        Claim claim = claims.get(mob);
        return claim == null ? null : claim.lastHitter;
    }

    public void forget(UUID mob) {
        claims.remove(mob);
    }
}
