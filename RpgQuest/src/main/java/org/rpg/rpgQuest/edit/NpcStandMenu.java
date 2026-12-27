package org.rpg.rpgQuest.edit;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgQuest.content.Npc;
import org.rpg.rpgQuest.content.Quest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 인물을 골라 서 있는 곳에 바로 세우는 창. 아직 세우지 않은 인물이 앞에 나온다. */
final class NpcStandMenu extends KindMenu {

    private static final String TITLE = "§8NPC 세우기";

    private final Editor editor;
    private final Kind kind;

    NpcStandMenu(Editor editor, Kind kind, Runnable back) {
        super(editor, kind, TITLE, () -> kind.store().ids().stream().sorted(Comparator.comparing(id -> isPlaced(kind, id))).toList(),
                player -> ChatPrompt.ask(editor.plugin(), player, "새 NPC의 이름을 입력하세요. 지금 서 있는 곳에 세웁니다.",
                        name -> editor.standNpc(player, name), () -> editor.openNpcStand(player, back)), back);
        this.editor = editor;
        this.kind = kind;
    }

    private static boolean isPlaced(Kind kind, String id) {
        ConfigurationSection npc = kind.store().raw(id); // 파일에 잘못 적은 항목이면 null
        return npc != null && npc.contains("at");
    }

    @Override
    protected ItemStack icon(Player player, String id) {
        List<String> lore = new ArrayList<>(List.of("§8" + id));
        Npc npc = editor.content().npcs().get(id);
        if (npc == null) {
            lore.add("§c잠김: " + kind.store().problems().get(id));
            lore.add("§e클릭: 고치는 창 열기");
            return button(Material.BARRIER, "§f" + editor.label(kind, id), lore);
        }
        List<String> quests = editor.content().quests().all().stream().filter(quest -> id.equals(quest.giver())).map(Quest::name).toList();
        if (!quests.isEmpty()) lore.add("§7주는 퀘스트: §f" + quests.getFirst() + (quests.size() > 1 ? " §7등 " + quests.size() + "개" : ""));
        if (npc.visible() != null) lore.add("§7조건을 만족하는 유저에게만 보입니다.");
        boolean placed = npc.at() != null;
        lore.add(placed ? "§a서 있음: §f" + npc.at().describe() : "§7아직 세우지 않았습니다.");
        lore.add(placed ? "§e왼쪽 클릭: 여기로 옮기기" : "§e왼쪽 클릭: 여기에 세우기");
        if (placed) lore.add("§e오른쪽 클릭: 그곳으로 가기 · Q: 치우기");
        lore.add("§8쉬프트+클릭: 고치는 창 열기");
        return button(placed ? Material.PLAYER_HEAD : Material.ARMOR_STAND, (placed ? "§a" : "§f") + editor.label(kind, id), lore);
    }

    @Override
    protected void onPick(Player player, String id, ClickType click) {
        Runnable back = () -> show(player);
        Npc npc = editor.content().npcs().get(id);
        if (!kind.store().exists(id)) {
            refresh(player);
        } else if (npc == null || click.isShiftClick()) {
            editor.open(player, kind, id, back);
        } else if (Buttons.isDrop(click)) {
            if (npc.at() != null) confirm(player, "NPC 치우기", id, "을(를) 치울까요?", List.of("§7대화와 퀘스트는 그대로 남고, 다시 세울 수 있습니다."), () -> {
                editor.takeNpcAway(player, id);
                show(player);
            });
        } else if (click.isRightClick()) {
            if (npc.at() != null) Editor.guard(player, () -> goTo(player, npc));
        } else if (npc.at() != null) {
            confirm(player, "NPC 옮기기", id, "을(를) 여기로 옮길까요?", List.of("§7지금 서 있는 곳: §f" + npc.at().describe()), () -> editor.placeNpc(player, id));
        } else {
            player.closeInventory(); // 세워진 모습이 바로 보이게 한다
            editor.placeNpc(player, id);
        }
    }

    private void confirm(Player player, String title, String id, String question, List<String> details, Runnable onYes) {
        new ConfirmMenu(plugin(), "§8" + title, "§f" + editor.label(kind, id) + question, details, onYes, () -> show(player)).open(player);
    }

    private static void goTo(Player player, Npc npc) {
        Location location = npc.at().toLocation();
        if (location == null) throw new IllegalArgumentException("서버에 없는 월드입니다: " + npc.at().describe());
        player.closeInventory();
        player.teleport(location);
    }
}
