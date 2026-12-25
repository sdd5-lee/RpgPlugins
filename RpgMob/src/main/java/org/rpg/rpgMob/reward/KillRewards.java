package org.rpg.rpgMob.reward;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgMob.api.MobView;
import org.rpg.rpgMob.api.RpgMobKillEvent;
import org.rpg.rpgMob.content.Drop;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.content.Settings;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.ground.Grounds;
import org.rpg.rpgMob.ground.IdleTracker;
import org.rpg.rpgMob.link.ItemNames;
import org.rpg.rpgMob.link.Money;
import org.rpg.rpgMob.link.Party;
import org.rpg.rpgMob.mob.MobMark;
import org.rpg.rpgMob.mob.Owners;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** 몬스터가 죽었을 때 주인을 찾아 경험치, 돈, 전리품을 준다. */
public final class KillRewards {

    private static final String IDLE_NOTICE = "§e[사냥] §f오랫동안 움직이지 않아 경험치와 전리품을 받지 못합니다. 움직이면 바로 풀립니다.";
    private static final String NOT_OWNER_NOTICE = "§e[사냥] §f다른 유저가 먼저 때린 몬스터라 전리품을 받지 못했습니다.";
    private static final String FULL_NOTICE = "§e[사냥] §f인벤토리가 가득 차서 전리품이 발밑에 떨어졌습니다. 5분 안에 주워 주세요.";

    private final RpgCoreApi core;
    private final RpgStatApi stats;
    private final Supplier<Settings> settings;
    private final Grounds grounds;
    private final IdleTracker idle;
    private final Owners owners;
    private final ExpService exp;
    private final LootRoller loot;
    private final Party party;
    private final Money money;

    public KillRewards(RpgCoreApi core, RpgStatApi stats, Supplier<Settings> settings, Grounds grounds, IdleTracker idle,
                       Owners owners, ExpService exp, LootRoller loot, Party party, Money money) {
        this.core = core;
        this.stats = stats;
        this.settings = settings;
        this.grounds = grounds;
        this.idle = idle;
        this.owners = owners;
        this.exp = exp;
        this.loot = loot;
        this.party = party;
        this.money = money;
    }

    /** 자리를 비운 유저는 주인이 되지 못한다. 그래서 다른 사람의 사냥을 막지도 않는다. */
    public void hit(LivingEntity mob, Player player) {
        if (idle.isIdle(player)) core.sendNotice(player, IDLE_NOTICE);
        else owners.hit(mob.getUniqueId(), player.getUniqueId());
    }

    public void died(LivingEntity mob, MobMark mark, MobDef def) {
        UUID ownerId = owners.owner(mob.getUniqueId());
        UUID lastHitter = owners.lastHitter(mob.getUniqueId());
        owners.forget(mob.getUniqueId());
        if (!mark.rewards()) return;
        Player owner = ownerId == null ? null : Bukkit.getPlayer(ownerId);
        if (owner == null || idle.isIdle(owner)) return;

        List<Player> members = party.online(owner);
        if (!ownerId.equals(lastHitter)) {
            Player other = Bukkit.getPlayer(lastHitter);
            if (other != null && !members.contains(other)) core.sendNotice(other, NOT_OWNER_NOTICE);
        }

        Ground here = grounds.at(mob.getLocation());
        List<Player> nearby = members.stream().filter(member -> member.equals(owner) || isTogether(member, mob, here)).toList();
        int top = nearby.stream().mapToInt(stats::getLevel).max().orElseThrow();
        // 죽은 주인도 자기가 잡은 몫은 받는다
        List<Player> sharers = nearby.stream().filter(member -> member.equals(owner) || !member.isDead() && !idle.isIdle(member)).toList();

        giveExp(sharers, owner, top, mark, def);
        double cut = cut(owner, top, mark.level());
        giveMoney(owner, mark, def, cut);
        giveLoot(owner, mob.getLocation(), drops(mark, def, here), cut);
        Bukkit.getPluginManager().callEvent(new RpgMobKillEvent(mob, new MobView(mark.id(), mark.level(), def.role().elite(), mark.ground()), owner, sharers));
    }

    /** 사냥터에서 잡았으면 같은 사냥터에, 밖에서 잡았으면 가까이에 있어야 한다. */
    private boolean isTogether(Player member, LivingEntity mob, Ground here) {
        if (here != null) return here.contains(member.getLocation());
        double range = settings.get().shareRange();
        return member.getWorld().equals(mob.getWorld()) && member.getLocation().distanceSquared(mob.getLocation()) <= range * range;
    }

    private double cut(Player player, int top, int mobLevel) {
        Settings.LevelGap gap = settings.get().levelGap();
        double byParty = gap.cut(top, mobLevel);
        return gap.checkMember() ? Math.max(byParty, gap.cut(stats.getLevel(player), mobLevel)) : byParty;
    }

    private void giveExp(List<Player> sharers, Player owner, int top, MobMark mark, MobDef def) {
        double total = settings.get().exp().at(mark.level()) * def.role().exp() * def.exp() * (1 + settings.get().bonus(sharers.size()));
        for (Player player : sharers) {
            double cut = cut(player, top, mark.level());
            exp.add(player, Math.round(total / sharers.size() * (1 - cut)));
            if (cut <= 0) continue;
            String what = player.equals(owner) ? "경험치와 전리품이 " : "경험치가 ";
            core.sendNotice(player, "§e[사냥] §f레벨 차이가 커서 " + what + Math.round(cut * 100) + "% 줄었습니다.");
        }
    }

    private void giveMoney(Player owner, MobMark mark, MobDef def, double cut) {
        double amount = settings.get().money().at(mark.level()) * def.role().money() * def.money()
                * (1 + stats.getStats(owner).luck() * settings.get().luckMoney() / 100) * (1 - cut);
        if (Math.round(amount) > 0) money.give(owner, Math.round(amount));
    }

    /** 몬스터 자신의 드롭. 일반 몬스터면 사냥터의 공통 드롭도 더한다. */
    private List<Drop> drops(MobMark mark, MobDef def, Ground here) {
        Ground ground = mark.ground() == null ? here : grounds.store().get(mark.ground());
        if (def.role().elite() || ground == null) return def.drops();
        List<Drop> all = new ArrayList<>(def.drops());
        all.addAll(ground.drops());
        return all;
    }

    private void giveLoot(Player owner, Location at, List<Drop> drops, double cut) {
        List<ItemStack> items = loot.roll(drops, stats.getStats(owner).luck(), cut);
        if (items.isEmpty()) return;
        if (settings.get().dropOnGround()) {
            items.forEach(item -> at.getWorld().dropItemNaturally(at, item));
            return;
        }
        announce(owner, items);
        if (owner.isDead()) {
            core.giveItems(owner, items, "사냥"); // 보관함으로 간다
            return;
        }
        Map<Integer, ItemStack> left = owner.getInventory().addItem(items.toArray(ItemStack[]::new));
        if (left.isEmpty()) return;
        for (ItemStack item : left.values()) {
            Item dropped = owner.getWorld().dropItem(owner.getLocation(), item);
            dropped.setOwner(owner.getUniqueId());
        }
        core.sendNotice(owner, FULL_NOTICE);
    }

    private void announce(Player owner, List<ItemStack> items) {
        if (!settings.get().lootMessage()) return;
        Map<String, Integer> amounts = new LinkedHashMap<>();
        for (ItemStack item : items) amounts.merge(ItemNames.display(item), item.getAmount(), Integer::sum);
        amounts.forEach((name, amount) -> owner.sendMessage("§8[전리품] §f" + name + " §7" + amount + "개"));
        owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.4f, 1.2f);
    }
}
