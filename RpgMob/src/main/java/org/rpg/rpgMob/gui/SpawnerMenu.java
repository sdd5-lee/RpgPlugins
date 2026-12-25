package org.rpg.rpgMob.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.ChoiceMenu;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgMob.RpgMob;
import org.rpg.rpgMob.mob.MobEngine;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 사냥터 한 곳의 스포너를 보고, 만들고, 지우는 창. */
final class SpawnerMenu extends PagedMenu<MobEngine.SpawnPoint> {

    private static final int HELP_SLOT = 47;
    private static final int ADD_SLOT = 51;
    private static final int MAX_MOBS = 500;
    private static final int MAX_COOLDOWN = 86_400;

    private final RpgMob plugin;
    private final Editing editing;
    private final String ground;

    SpawnerMenu(RpgMob plugin, Editing editing, String ground, Runnable back) {
        super(plugin, "§8스포너: " + ground, back);
        this.plugin = plugin;
        this.editing = editing;
        this.ground = ground;
    }

    @Override
    protected List<MobEngine.SpawnPoint> entries(Player player) {
        return plugin.spawns().engine().spawners(ground);
    }

    @Override
    protected ItemStack icon(Player player, MobEngine.SpawnPoint point) {
        return button(Material.SPAWNER, "§b" + point.mob(), List.of("§f" + point.location(), "§7살아 있는 몬스터 " + point.alive() + "/" + point.max(), "§8" + point.name(), "§8Q: 지우기"));
    }

    @Override
    protected void drawExtra(Player player) {
        set(HELP_SLOT, button(Material.BOOK, "§f숫자를 바꾸려면 지우고 다시 만듭니다.", List.of("§7레벨은 사냥터의 권장 레벨을 따릅니다.")));
        set(ADD_SLOT, button(Material.LIME_CONCRETE, "§a스포너 만들기", List.of("§7몬스터를 고른 뒤, 만들 곳에 서서", "§7숫자를 입력합니다.")));
    }

    @Override
    protected void onPick(Player player, MobEngine.SpawnPoint point, ClickType click) {
        if (click != ClickType.DROP && click != ClickType.CONTROL_DROP) return;
        editing.run(player, () -> plugin.spawns().engine().removeSpawner(point.name()));
        refresh(player);
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot != ADD_SLOT) return;
        Map<String, String> mobs = new LinkedHashMap<>();
        plugin.mobs().all().forEach(def -> mobs.put(def.id(), def.id() + " §7" + def.role().name() + " " + def.minLevel() + "~" + def.maxLevel()));
        new ChoiceMenu(plugin, "§8나올 몬스터", mobs, mob -> ask(player, mob), () -> show(player)).open(player);
    }

    private void ask(Player player, String mob) {
        ChatPrompt.ask(plugin, player, "만들 곳에 서서 최대 수와 다시 나오는 시간(초)을 입력하세요. 예: 5 10", text -> {
            editing.run(player, () -> create(player, mob, text));
            show(player);
        }, () -> show(player));
    }

    private void create(Player player, String mob, String text) {
        if (!text.matches("\\d{1,3} \\d{1,5}")) throw new IllegalArgumentException("5 10처럼 숫자 두 개를 띄어서 적어 주세요: " + text);
        String[] numbers = text.split(" ");
        int max = Integer.parseInt(numbers[0]);
        int cooldown = Integer.parseInt(numbers[1]);
        if (max < 1 || max > MAX_MOBS || cooldown < 1 || cooldown > MAX_COOLDOWN) {
            throw new IllegalArgumentException("최대 수는 1~" + MAX_MOBS + ", 시간은 1~" + MAX_COOLDOWN + "초까지 쓸 수 있습니다.");
        }
        String name = plugin.createSpawner(plugin.grounds().store().require(ground), plugin.mobs().require(mob), player.getLocation(), max, cooldown);
        player.sendMessage("§a[설정] " + name + " 스포너를 만들었습니다.");
    }
}
