package org.rpg.rpgMob.reward;

import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgMob.content.ExpTable;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.function.Supplier;

/** 경험치를 모아 레벨을 올린다. 레벨은 RpgStat, 남은 경험치는 RpgCore의 유저 데이터에 저장한다. */
public final class ExpService {

    private static final String MODULE = "rpgmob";

    private final RpgCoreApi core;
    private final RpgStatApi stats;
    private final Supplier<ExpTable> table;

    public ExpService(RpgCoreApi core, RpgStatApi stats, Supplier<ExpTable> table) {
        this.core = core;
        this.stats = stats;
        this.table = table;
    }

    public void add(Player player, long amount) {
        if (amount <= 0) return;
        int before = stats.getLevel(player);
        if (table.get().needed(before) == 0) return;

        int pointsBefore = stats.getAvailablePoints(player);
        int level = before;
        long exp = exp(player);
        exp = exp > Long.MAX_VALUE - amount ? Long.MAX_VALUE : exp + amount;
        for (long needed = table.get().needed(level); needed > 0 && exp >= needed; needed = table.get().needed(level)) {
            try {
                stats.setLevel(player, level + 1);
            } catch (IllegalArgumentException e) {
                // levels.yml이 RpgStat의 최고 레벨보다 길다. 더 오르지 않게 가득 찬 채로 둔다
                exp = needed;
                break;
            }
            exp -= needed;
            level++;
        }
        save(player, level, table.get().needed(level) == 0 ? 0 : exp);
        if (level > before) announce(player, level, stats.getAvailablePoints(player) - pointsBefore);
    }

    private static void announce(Player player, int level, int points) {
        String detail = level + "레벨" + (points > 0 ? " · 스탯 포인트 +" + points : "");
        player.sendTitle("§6레벨 업!", "§f" + detail, 5, 40, 15);
        player.sendMessage("§6[레벨 업] §f" + detail);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 1, 1);
    }

    private void save(Player player, int level, long exp) {
        ConfigurationSection data = core.getData(player, MODULE);
        data.set("level", level);
        data.set("exp", exp);
        core.markChanged(player);
    }

    /** 관리자가 레벨을 바꿨으면 남은 경험치는 0으로 본다. */
    public long exp(Player player) {
        ConfigurationSection data = core.getData(player, MODULE);
        return data.getInt("level") == stats.getLevel(player) ? Math.max(0, data.getLong("exp")) : 0;
    }

    /** 더 오를 수 없으면 0. */
    public long needed(Player player) {
        return table.get().needed(stats.getLevel(player));
    }

    /** 0부터 1까지. 더 오를 수 없으면 1. */
    public float progress(Player player) {
        long needed = needed(player);
        return needed == 0 ? 1 : (float) Math.clamp((double) exp(player) / needed, 0, 1);
    }
}
