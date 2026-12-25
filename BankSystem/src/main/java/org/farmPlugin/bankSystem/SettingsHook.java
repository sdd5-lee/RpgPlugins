package org.farmPlugin.bankSystem;

import org.bukkit.Material;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SettingsPage;

import java.util.ArrayList;
import java.util.List;

/** /서버설정의 수표 창. RpgCore가 있을 때만 불러온다. */
final class SettingsHook {

    private static final int MAX_AMOUNT = 1_000_000_000;

    private SettingsHook() {
    }

    static void register(Plugin plugin, ChequeSettings settings) {
        RpgCoreApi core = plugin.getServer().getServicesManager().load(RpgCoreApi.class);
        List<Field> fields = new ArrayList<>();
        int number = 1;
        for (ChequeSettings.Tier tier : ChequeSettings.DEFAULT_TIERS) {
            String path = "cheque-items." + tier.id();
            fields.add(Fields.decimal(path + ".min-amount", number + "번 수표의 최소 금액", tier.minAmount(), Math.max(100, tier.minAmount() / 10.0), 1, MAX_AMOUNT,
                    "이 금액부터 아래 아이템으로 나옵니다.", "1번부터 차례로 확인합니다."));
            fields.add(Fields.material(path + ".material", number + "번 수표의 아이템", tier.material()));
            number++;
        }
        fields.add(Fields.material("cheque-items.default.material", "더 적은 금액의 아이템", ChequeSettings.DEFAULT_MATERIAL));
        fields.add(Fields.text("cheque-text.name", "수표 이름", ChequeSettings.DEFAULT_NAME, "{amount}: 금액"));
        fields.add(Fields.lines("cheque-text.lore", "수표 설명", "{amount}: 금액, {player}: 발행한 유저"));
        core.registerSettings(SettingsPage.of(plugin, core, "수표", Material.PAPER, "banksystem.admin",
                core.openConfig(plugin.getDataFolder().toPath().resolve("config.yml"), settings::read), fields,
                "금액마다 다른 아이템, 이름, 설명", "이미 뽑은 수표는 바뀌지 않습니다."));
    }
}
