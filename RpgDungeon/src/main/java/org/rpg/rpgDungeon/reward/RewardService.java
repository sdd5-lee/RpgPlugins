package org.rpg.rpgDungeon.reward;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.ClaimResult;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgDungeon.content.Boss;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.content.Loot;
import org.rpg.rpgDungeon.run.Member;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Services;
import org.rpg.rpgDungeon.run.Text;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToDoubleFunction;

/** 던전을 깼을 때의 기록과 보상. */
public final class RewardService {

    private static final double FULL = 100;
    private static final long MILLIS = 1000;

    /** 한 사람이 이번 도전에서 한 일. 모두 파티 전체에 대한 %다. */
    private record Share(double dealt, double healed, double taken, double needed) {
        /** 셋 중 하나라도 기준을 넘으면 된다. 막타와는 상관없다(P4). */
        private boolean passed() {
            return dealt >= needed || healed >= needed || taken >= needed;
        }

        private String describe() {
            return "§7준 피해 §f" + whole(dealt) + "% §7· 회복 §f" + whole(healed) + "% §7· 받은 피해 §f" + whole(taken) + "% §7(하나라도 "
                    + String.format(Locale.ROOT, "%.1f", needed).replace(".0", "") + "%를 넘으면 상자)";
        }

        private static long whole(double percent) {
            return Math.round(percent);
        }
    }

    /**
     * 던전 하나를 깬 결과.
     *
     * @param boss  보스를 잡은 것이 아니면 null
     * @param share 보스를 잡은 것이 아니면 null
     * @param rolls 상자의 표를 뽑는 횟수
     */
    private record Result(Dungeon dungeon, Boss boss, Share share, int rolls) {
    }

    /** 접속이 끊긴 사이에 깨서 아직 받지 못한 것. */
    private record Owed(Result result, long until) {
    }

    private final Services services;
    private final DailyCounts daily;
    private final Map<UUID, Owed> owed = new HashMap<>();

    public RewardService(Services services, DailyCounts daily) {
        this.services = services;
        this.daily = daily;
    }

    // ==========================================
    // 나누기
    // ==========================================

    /** @param chest 접속해 있는 사람의 상자 */
    public void settle(Run run, LootChest chest) {
        Boss boss = run.boss();
        List<Member> fighters = run.members().stream().filter(Member::fighting).toList();
        double needed = run.settings().rewards().share() / Math.max(1, run.players());
        int rolls = run.settings().rewards().rolls(run.players());
        Map<Member, Share> shares = new HashMap<>();
        for (Member member : fighters) {
            shares.put(member, new Share(percent(member, fighters, Member::dealt), percent(member, fighters, Member::healed), percent(member, fighters, Member::taken), needed));
        }
        for (Member member : fighters) {
            Result result = new Result(run.dungeon(), boss, boss == null ? null : shares.get(member), rolls);
            Player player = member.player();
            if (player != null) give(player, result, chest);
            else owed.put(member.id(), new Owed(result, System.currentTimeMillis() + run.settings().awaySeconds() * MILLIS));
        }
        if (run.dungeon().ragnarok()) services.quests().finishRagnarok(run.online());
    }

    private static double percent(Member member, Collection<Member> all, ToDoubleFunction<Member> value) {
        double total = all.stream().mapToDouble(value).sum();
        return total <= 0 ? 0 : value.applyAsDouble(member) / total * FULL;
    }

    /** 접속이 끊긴 사이에 깬 던전이 있으면 지금 준다. 상자의 내용은 보관함으로 간다. */
    public void settleOwed(Player player) {
        Owed found = owed.remove(player.getUniqueId());
        owed.values().removeIf(one -> one.until() < System.currentTimeMillis());
        if (found == null || found.until() < System.currentTimeMillis()) return;
        player.sendMessage(Text.PREFIX + "접속이 끊긴 사이에 " + found.result().dungeon().name() + "을(를) 해냈습니다.");
        give(player, found.result(), null);
    }

    // ==========================================
    // 주기
    // ==========================================

    /** @param chest 없으면 null이고, 상자의 내용은 보관함으로 간다 */
    private void give(Player player, Result result, LootChest chest) {
        Dungeon dungeon = result.dungeon();
        if (dungeon.kind() == Dungeon.Kind.EMBER) services.quests().extinguishEmber(player, dungeon.world());
        if (dungeon.record() != null && !services.core().hasClaimed(player, dungeon.record())) services.core().claimOnce(player, dungeon.record(), dungeon.name(), dungeon.rewards());
        Boss boss = result.boss();
        if (boss == null) return;
        if (dungeon.kind() == Dungeon.Kind.BOSS) services.quests().bossKilled(player, boss.id());
        else if (boss.rewards().isEmpty()) return;

        Share share = result.share();
        player.sendMessage("  " + share.describe());
        if (share.passed()) giveFirst(player, boss);
        else player.sendMessage("  §7상자를 받지 못했습니다. 세 가지 모두 기준을 넘지 못했습니다.");
        giveDaily(player, dungeon, boss, share.passed() ? result.rolls() : 0, chest);
    }

    /** 받았다는 횟수를 먼저 저장하고, 저장에 성공했을 때만 준다. */
    private void giveDaily(Player player, Dungeon dungeon, Boss boss, int rolls, LootChest chest) {
        int used = daily.used(player, boss.id());
        if (used >= daily.limit()) {
            player.sendMessage("  §7오늘 받을 수 있는 보상 " + daily.limit() + "번을 모두 받았습니다.");
            return;
        }
        daily.set(player, boss.id(), used + 1);
        services.core().saveThen(player, () -> {
            services.core().giveRewards(player, boss.rewards().clear(), dungeon.name());
            List<ItemStack> items = new ArrayList<>();
            for (int i = 0; i < rolls; i++) items.addAll(roll(player, boss));
            if (chest != null) chest.put(player, items);
            else if (!items.isEmpty()) services.core().storeItems(player.getUniqueId(), items, dungeon.name());
            String opened = items.isEmpty() ? "" : chest != null ? "§e상자가 나타났습니다. 때려서 여세요. " : "§e상자에서 나온 것을 보관함에 넣었습니다. ";
            player.sendMessage("  " + opened + "§7오늘 남은 보상 " + daily.left(player, boss.id()) + "번");
        }, () -> {
            daily.set(player, boss.id(), used);
            player.sendMessage(Text.PREFIX + "§c기록을 저장하지 못해 보상을 주지 못했습니다. 관리자에게 알려 주세요.");
        });
    }

    private List<ItemStack> roll(Player player, Boss boss) {
        double luck = 1 + services.stats().getStats(player).luck() * services.content().settings().rewards().luckChance() / FULL;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<ItemStack> result = new ArrayList<>();
        for (Loot loot : boss.rewards().chest()) {
            double chance = loot.luck() ? loot.chance() * luck : loot.chance();
            if (random.nextDouble(FULL) >= chance) continue;
            String item = loot.items().get(random.nextInt(loot.items().size()));
            result.addAll(services.core().createItems(item, random.nextInt(loot.min(), loot.max() + 1)));
        }
        return result;
    }

    /** 처음 깬 사람에게 한 번만 주는 보상. 전직 조건처럼 다른 모듈이 이 기록을 보므로, 줄 것이 없어도 남긴다. */
    private void giveFirst(Player player, Boss boss) {
        String source = "boss:" + boss.id() + ":first";
        if (services.core().hasClaimed(player, source)) return;
        List<Reward> rewards = new ArrayList<>(boss.rewards().first().rewards());
        List<String> equipment = boss.rewards().firstEquipment();
        if (!equipment.isEmpty()) {
            String chosen = equipment.get(ThreadLocalRandom.current().nextInt(equipment.size()));
            rewards.add((receiver, context) -> services.core().createItems(chosen, 1).forEach(context::addItem));
        }
        ClaimResult claimed = services.core().claimOnce(player, source, boss.name() + " 첫 처치", new RewardSet(rewards));
        if (claimed == ClaimResult.ACCEPTED) player.sendMessage("  §6" + boss.name() + "을(를) 처음 쓰러뜨렸습니다!" + (rewards.isEmpty() ? "" : " 첫 처치 보상을 받았습니다."));
    }
}
