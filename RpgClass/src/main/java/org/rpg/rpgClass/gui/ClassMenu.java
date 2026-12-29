package org.rpg.rpgClass.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgClass.core.ClassDefinition;
import org.rpg.rpgClass.core.ClassService;
import org.rpg.rpgClass.core.StageRule;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.List;

/** 지금 직업과 전직 단계를 보고 전직하는 창. 직업이 있는 유저에게만 연다. */
public final class ClassMenu extends Menu {

    private static final int INFO_SLOT = 4;
    private static final int FIRST_STAGE_ROW = 9;
    private static final int CHANGE_SLOT = 22;

    private final ClassService service;

    private ClassMenu(Plugin plugin, ClassService service) {
        super(plugin, 3, "§8직업");
        this.service = service;
    }

    /** 직업이 없으면 고르는 창을 연다. */
    public static void openFor(Plugin plugin, ClassService service, Player player) {
        if (!service.isLoaded(player)) player.sendMessage("§c[직업] 아직 불러오는 중입니다. 잠시 후 다시 해 주세요.");
        else if (service.definition(player) == null) new ChooseMenu(plugin, service).open(player);
        else new ClassMenu(plugin, service).open(player);
    }

    @Override
    protected void draw(Player player) {
        ClassDefinition definition = service.definition(player);
        if (definition == null) return;
        int stage = service.getStage(player);
        List<String> lore = new ArrayList<>();
        lore.add("§7" + stage + "차 · " + definition.name());
        lore.add("§7특화 스탯: §f" + definition.stat().displayName() + " " + Numbers.format(service.statsOf(player).get(definition.stat())));
        lore.add("§e★ 추천 스탯: §f" + String.join(" §7다음 §f", definition.recommended().stream().map(GeneralStat::displayName).toList()) + " §e/스탯");
        for (StatModifier modifier : service.bonus(definition, service.statsOf(player))) {
            boolean percent = modifier.stat() instanceof DetailStat detail && detail.percentUnit();
            lore.add("§7직업 보너스: §f" + modifier.stat().displayName() + " §a+" + Numbers.format(modifier.amount()) + (percent ? "%" : ""));
        }
        lore.add("§7무기: §f" + definition.weaponName());
        set(INFO_SLOT, ChooseMenu.clean(button(definition.icon(), "§6" + definition.title(stage), lore), true));

        for (int i = 1; i <= service.config().maxStage(); i++) set(stageSlot(i), stageIcon(player, definition, i, stage));
        set(CHANGE_SLOT, button(Material.WRITABLE_BOOK, "§f직업 바꾸기", List.of("§7클릭하면 다른 직업을 봅니다.")));
    }

    /** 다섯 단계까지는 한 칸씩 띄워 가운데에 놓는다. */
    private int stageSlot(int stage) {
        int count = service.config().maxStage();
        int gap = count <= 5 ? 2 : 1;
        int width = (count - 1) * gap + 1;
        return FIRST_STAGE_ROW + Math.max(0, (9 - width) / 2) + (stage - 1) * gap;
    }

    private ItemStack stageIcon(Player player, ClassDefinition definition, int stage, int current) {
        String name = stage + "차 · " + definition.title(stage);
        if (stage <= current) return button(Material.LIME_DYE, "§a" + name, List.of(stage == current ? "§f지금 단계" : "§7지난 단계"));
        if (stage > current + 1) return button(Material.GRAY_DYE, "§8" + name, List.of("§8앞 단계를 먼저 마쳐야 합니다."));

        StageRule rule = service.nextStage(player);
        List<String> lore = new ArrayList<>();
        for (ClassService.Check check : service.checks(player, rule)) lore.add((check.met() ? "§a✔ " : "§c✘ ") + "§f" + check.text());
        if (rule.auto()) lore.add("§7조건을 채우면 바로 전직합니다.");
        boolean ready = service.canAdvance(player);
        if (ready) lore.add("§e클릭하여 전직");
        return ChooseMenu.clean(button(ready ? Material.NETHER_STAR : Material.YELLOW_DYE, "§e" + name, lore), ready);
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (!service.isLoaded(player) || service.definition(player) == null) return;
        if (slot == CHANGE_SLOT) {
            new ChooseMenu(plugin(), service).open(player);
            return;
        }
        StageRule rule = service.nextStage(player);
        if (rule == null || slot != stageSlot(rule.stage())) return;
        if (!service.canAdvance(player)) {
            service.core().sendNotice(player, "§c[직업] 전직 조건이 부족합니다.");
            return;
        }
        String title = service.definition(player).title(rule.stage());
        new ConfirmMenu(plugin(), "§8" + rule.stage() + "차 전직", "§f" + title + " 전직을 하시겠습니까?",
                List.of("§7전직한 뒤에는 직업을 바꿀 때", "§7직업 변경권이 필요합니다."), () -> {
            String problem = service.isLoaded(player) ? service.advance(player, rule.stage()) : null;
            if (problem != null) player.sendMessage("§c[직업] " + problem);
        }, () -> open(player)).open(player);
    }
}
