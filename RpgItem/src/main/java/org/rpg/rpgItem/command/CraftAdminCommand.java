package org.rpg.rpgItem.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.RpgItem;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.craft.ItemRef;
import org.rpg.rpgItem.craft.Recipe;
import org.rpg.rpgItem.gui.Menus;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** /제작관리. 레시피를 만들고 고친다. */
public record CraftAdminCommand(RpgItem plugin, Menus menus) implements TabExecutor {

    private static final String PREFIX = "§a[제작관리] ";
    private static final int MAX_AMOUNT = 9999;
    private static final String AUTO = "자동";
    private static final List<String> SUBCOMMANDS = List.of("생성", "수정", "재료추가", "가격", "장소", "조각교환", "삭제", "목록", "열기", "리로드");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            if (!run(sender, args)) help(sender);
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c[제작관리] " + e.getMessage());
        }
        return true;
    }

    /** 형식이 맞지 않으면 false. */
    private boolean run(CommandSender sender, String[] args) {
        if (args.length == 0) return false;
        switch (args[0]) {
            case "목록" -> {
                if (sender instanceof Player player) menus.recipeList(player);
                else list(sender);
            }
            case "리로드" -> reload(plugin, sender);
            case "생성" -> {
                if (args.length != 2) return false;
                Player player = player(sender);
                Recipe recipe = menus.book().create(args[1], held(player));
                player.sendMessage(PREFIX + args[1] + " 제작법을 만들었습니다. 재료를 골라 주세요.");
                menus.edit(player, recipe);
            }
            case "수정" -> {
                if (args.length != 2) return false;
                menus.edit(player(sender), recipe(args[1]));
            }
            case "재료추가" -> {
                if (args.length < 2 || args.length > 4) return false;
                ItemRef ref = args.length == 4 ? ItemRef.parse(args[3], menus.content().get()) : ItemRef.of(held(player(sender)), menus.items());
                int amount = args.length >= 3 ? (int) Completions.number(args[2], 1, MAX_AMOUNT) : held(player(sender)).getAmount();
                menus.book().put(recipe(args[1]).addIngredient(ref, amount));
                sender.sendMessage(PREFIX + ref.displayName(menus.content().get()) + "§a " + amount + "개를 재료로 넣었습니다.");
            }
            case "가격" -> {
                if (args.length != 3) return false;
                long price = Completions.number(args[2], 0, Recipe.MAX_PRICE);
                menus.book().put(recipe(args[1]).withPrice(price));
                sender.sendMessage(PREFIX + args[1] + "의 제작비를 " + price + "원으로 정했습니다.");
            }
            case "장소" -> {
                if (args.length < 3) return false;
                Set<String> stations = new LinkedHashSet<>();
                if (!args[2].equals(AUTO)) {
                    for (String name : Arrays.copyOfRange(args, 2, args.length)) stations.add(forge(name).name());
                }
                menus.book().put(recipe(args[1]).withStations(stations));
                sender.sendMessage(PREFIX + args[1] + "의 장소: " + (stations.isEmpty() ? "등급별 장소" : String.join(", ", stations)));
            }
            case "조각교환" -> {
                if (args.length != 3) return false;
                exchange(sender, args[1], args[2]);
            }
            case "삭제" -> {
                if (args.length != 2) return false;
                if (!menus.book().remove(args[1])) throw new IllegalArgumentException("없는 제작법입니다: " + args[1]);
                sender.sendMessage(PREFIX + args[1] + " 제작법을 지웠습니다.");
            }
            case "열기" -> {
                if (args.length != 3) return false;
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) throw new IllegalArgumentException("접속하지 않은 유저입니다: " + args[1]);
                switch (args[2]) {
                    case "분해" -> menus.dismantle(target);
                    case "룬" -> menus.rune(target);
                    default -> menus.forge(target, forge(args[2]));
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** 보스 조각을 정해진 개수만큼 모으면 장비와 바꾸는 레시피를 만든다(P3). */
    private void exchange(CommandSender sender, String equipmentId, String shardId) {
        Content content = menus.content().get();
        if (!(content.item(equipmentId) instanceof ItemDef.Equipment)) throw new IllegalArgumentException("없는 장비입니다: " + equipmentId);
        if (!(content.item(shardId) instanceof ItemDef.MaterialItem material) || !material.bossShard()) {
            throw new IllegalArgumentException("보스 조각으로 켜 둔 재료가 아닙니다. /장비관리 설정 의 재료에서 켤 수 있습니다: " + shardId);
        }
        Set<String> stations = content.forges().values().stream().filter(Forge::exchange).map(Forge::name).collect(Collectors.toSet());
        if (stations.isEmpty()) throw new IllegalArgumentException("조각을 교환하는 곳이 없습니다. /장비관리 설정 에서 정해 주세요.");
        int amount = content.shardExchangeAmount();
        menus.book().create(new Recipe("조각교환-" + equipmentId, stations, 0,
                List.of(new Recipe.Ingredient(new ItemRef.Registered(shardId), amount)), new ItemRef.Registered(equipmentId), 1));
        sender.sendMessage(PREFIX + "조각 " + amount + "개로 바꾸는 제작법을 만들었습니다: 조각교환-" + equipmentId);
    }

    private void list(CommandSender sender) {
        sender.sendMessage(PREFIX + "제작법 " + menus.book().all().size() + "개");
        for (Recipe recipe : menus.book().all()) {
            sender.sendMessage("§7- §f" + recipe.name() + " §7(재료 " + recipe.ingredients().size() + "종류, " + recipe.price() + "원, "
                    + (recipe.stations().isEmpty() ? "등급별 장소" : String.join(", ", recipe.stations())) + ")"
                    + (recipe.ingredients().isEmpty() ? " §c재료 없음" : ""));
        }
    }

    static void reload(RpgItem plugin, CommandSender sender) {
        try {
            int problems = plugin.reload();
            sender.sendMessage("§a[장비] 설정을 다시 읽었습니다." + (problems == 0 ? "" : " §c잘못된 항목 " + problems + "개는 뺐습니다. 콘솔을 확인하세요."));
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c[장비] 읽지 못해 이전 설정을 계속 씁니다: " + e.getMessage());
        }
    }

    private Recipe recipe(String name) {
        Recipe recipe = menus.book().get(name);
        if (recipe == null) throw new IllegalArgumentException("없는 제작법입니다: " + name);
        return recipe;
    }

    private Forge forge(String name) {
        Forge forge = menus.content().get().forges().get(name);
        if (forge == null) throw new IllegalArgumentException("없는 장소입니다: " + name);
        return forge;
    }

    static Player player(CommandSender sender) {
        if (sender instanceof Player player) return player;
        throw new IllegalArgumentException("게임 안에서만 쓸 수 있습니다.");
    }

    static ItemStack held(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir()) throw new IllegalArgumentException("아이템을 손에 들고 쓰세요.");
        return item;
    }

    private static void help(CommandSender sender) {
        sender.sendMessage(PREFIX + "명령어");
        sender.sendMessage("§f/제작관리 생성 <이름> §7손에 든 아이템을 만드는 제작법");
        sender.sendMessage("§f/제작관리 수정 <이름> §7편집 창 열기");
        sender.sendMessage("§f/제작관리 재료추가 <이름> [개수] [아이템] §7손에 든 아이템이나 rpgitem:이름, any:legendary:sword");
        sender.sendMessage("§f/제작관리 가격 <이름> <돈>");
        sender.sendMessage("§f/제작관리 장소 <이름> <장소...|자동>");
        sender.sendMessage("§f/제작관리 조각교환 <장비> <조각>");
        sender.sendMessage("§f/제작관리 목록 §7고르고, 새로 만들고, 지우는 창");
        sender.sendMessage("§f/제작관리 삭제 <이름>, 리로드");
        sender.sendMessage("§f/제작관리 열기 <유저> <장소|분해|룬> §7NPC가 창을 열어 줄 때");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Content content = menus.content().get();
        String typed = args[args.length - 1];
        if (args.length == 1) return Completions.match(typed, SUBCOMMANDS);
        List<String> forges = List.copyOf(content.forges().keySet());
        List<String> candidates = switch (args[0]) {
            case "수정", "삭제", "가격" -> args.length == 2 ? recipeNames() : List.of();
            case "재료추가" -> args.length == 2 ? recipeNames()
                    : args.length == 4 ? content.items().keySet().stream().map(id -> ItemRef.REGISTERED_PREFIX + id).toList() : List.of();
            case "장소" -> args.length == 2 ? recipeNames() : join(forges, AUTO);
            case "조각교환" -> content.items().values().stream()
                    .filter(def -> args.length == 2 ? def instanceof ItemDef.Equipment
                            : def instanceof ItemDef.MaterialItem material && material.bossShard())
                    .map(ItemDef::id).toList();
            case "열기" -> args.length == 2 ? Bukkit.getOnlinePlayers().stream().map(Player::getName).toList() : join(forges, "분해", "룬");
            default -> List.of();
        };
        return Completions.match(typed, candidates);
    }

    private List<String> recipeNames() {
        return menus.book().all().stream().map(Recipe::name).toList();
    }

    private static List<String> join(List<String> first, String... more) {
        List<String> all = new java.util.ArrayList<>(first);
        all.addAll(List.of(more));
        return all;
    }
}
