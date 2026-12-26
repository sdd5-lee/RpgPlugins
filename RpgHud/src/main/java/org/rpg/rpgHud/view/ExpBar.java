package org.rpg.rpgHud.view;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.rpg.rpgHud.HudSettings;
import org.rpg.rpgHud.draw.HudFrame;
import org.rpg.rpgMob.api.RpgMobApi;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.Locale;

/**
 * 레벨과 경험치. 리소스팩을 받은 유저에게는 배고픔 자리의 바와 가운데의 레벨로, 받지 않은 유저에게는 바닐라의 경험치 바로 보여 준다.
 * 화면에만 보이고 바닐라 경험치는 바꾸지 않는다.
 */
public final class ExpBar implements Runnable {

    /** 바닐라의 바를 다시 보내는 간격. 바닐라가 진짜 경험치를 보내면 바뀌기 때문이다. */
    public static final int PERIOD = 10;

    private final RpgStatApi stats;
    private final Screen screen;
    private final boolean mobs = Bukkit.getPluginManager().isPluginEnabled("RpgMob");
    private HudSettings settings;

    public ExpBar(RpgStatApi stats, Screen screen, HudSettings settings) {
        this.stats = stats;
        this.screen = screen;
        this.settings = settings;
    }

    public void configure(HudSettings settings) {
        this.settings = settings;
    }

    HudFrame.Exp frame(Player player) {
        double progress = progress(player);
        String number = progress >= 1 ? "MAX" : String.format(Locale.ROOT, "%.1f%%", Math.floor(progress * 1000) / 10);
        return new HudFrame.Exp((int) (progress * HudFrame.EXP_WIDTH), number, String.valueOf(stats.getLevel(player)));
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            InventoryType open = player.getOpenInventory().getType();
            if (open == InventoryType.ENCHANTING || open == InventoryType.ANVIL) {
                restore(player); // 이 창들은 클라이언트가 바닐라 레벨로 쓸 수 있는지 정한다
            } else if (settings.expBar() && screen.hasPack(player)) {
                player.sendExperienceChange(0, 0); // 가운데에 바닐라의 레벨 숫자가 겹쳐 나오지 않게 한다
            } else {
                player.sendExperienceChange((float) progress(player), stats.getLevel(player));
            }
        }
    }

    /** 모두 바닐라의 값으로 되돌린다. */
    public void restore() {
        Bukkit.getOnlinePlayers().forEach(ExpBar::restore);
    }

    private static void restore(Player player) {
        player.sendExperienceChange(player.getExp(), player.getLevel());
    }

    /** 0부터 1까지. 더 오를 수 없으면 1. */
    private double progress(Player player) {
        return Math.clamp(mobs ? Link.progress(player) : player.getExp(), 0, 1);
    }

    /** RpgMob이 없을 때 읽히지 않게 따로 둔다. */
    private static final class Link {

        private static double progress(Player player) {
            RpgMobApi api = Bukkit.getServicesManager().load(RpgMobApi.class);
            if (api == null) return 0;
            try {
                long needed = api.getNeededExp(player);
                return needed == 0 ? 1 : (double) api.getExp(player) / needed;
            } catch (IllegalStateException e) {
                return 0; // RpgCore가 데이터를 읽지 못해 곧 내보낼 유저다. RpgCore가 이미 로그에 남겼다
            }
        }
    }
}
