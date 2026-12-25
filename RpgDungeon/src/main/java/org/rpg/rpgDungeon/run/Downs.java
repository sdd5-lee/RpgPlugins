package org.rpg.rpgDungeon.run;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.farmPlugin.teamPlugin.api.MemberState;
import org.rpg.rpgDungeon.content.Settings;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 던전 하나의 쓰러진 사람들. 동료가 옆에서 웅크리면 일어나고, 시간이 지나면 관전으로 바뀐다. */
public final class Downs {

    private static final double LABEL_HEIGHT = 1.4;

    private static final class Fall {
        private final TextDisplay label;
        private int left;
        private int progress;

        private Fall(TextDisplay label, int left) {
            this.label = label;
            this.left = left;
        }
    }

    private final Run run;
    private final Settings.Downed settings;
    private final Map<UUID, Fall> falls = new HashMap<>();

    Downs(Run run, Settings.Downed settings) {
        this.run = run;
        this.settings = settings;
    }

    void add(Member member, Player player) {
        member.state = Member.State.DOWNED;
        player.setHealth(1);
        player.setFireTicks(0);
        player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, settings.time(), 0, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, settings.time(), 0, false, false));
        TextDisplay label = player.getWorld().spawn(player.getLocation().add(0, LABEL_HEIGHT, 0), TextDisplay.class, text -> {
            text.setBillboard(Display.Billboard.CENTER);
            text.setPersistent(false);
            text.setSeeThrough(true);
        });
        falls.put(member.id(), new Fall(label, settings.time()));
        run.services().parties().setMemberState(member.id(), MemberState.DOWNED);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_DEATH, 1, 0.7f);
        player.sendTitle("§c쓰러졌습니다", "§7동료가 옆에서 웅크리면 일어납니다", 5, 50, 10);
        for (Entity mob : run.mobs()) if (mob instanceof Mob hunter && player.equals(hunter.getTarget())) hunter.setTarget(null);
    }

    void tick() {
        for (UUID id : List.copyOf(falls.keySet())) {
            Fall fall = falls.get(id);
            Member member = run.member(id);
            Player player = member.player();
            if (player == null) {
                drop(id);
                member.state = Member.State.OUT; // 쓰러진 채로 나갔다
                continue;
            }
            Player helper = findHelper(player);
            if (helper == null) {
                fall.progress = 0;
                fall.left--;
            } else if (++fall.progress >= settings.reviveTime()) {
                revive(member, settings.health());
                run.broadcast("§a" + helper.getName() + "님이 " + member.name() + "님을 일으켰습니다.");
                continue;
            }
            if (fall.left <= 0) {
                eliminate(member);
                continue;
            }
            show(fall, player, helper);
        }
    }

    private void show(Fall fall, Player player, Player helper) {
        fall.label.teleport(player.getLocation().add(0, LABEL_HEIGHT, 0));
        String text;
        if (helper == null) {
            text = "§c쓰러짐 " + Text.seconds(fall.left) + "초\n§7옆에서 웅크리기";
        } else {
            text = "§a일으키는 중 " + fall.progress * 100 / settings.reviveTime() + "%";
            Text.actionBar(helper, text);
            player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 0.5, 0), 1, 0.4, 0.3, 0.4);
        }
        fall.label.setText(text);
        Text.actionBar(player, text.replace("\n§7옆에서 웅크리기", ""));
    }

    private Player findHelper(Player player) {
        return run.standing().stream().filter(other -> other.isSneaking() && isNear(other, player, settings.range()) && run.member(other).canMove())
                .findFirst().orElse(null);
    }

    private static boolean isNear(Player first, Player second, double range) {
        return first.getWorld().equals(second.getWorld()) && first.getLocation().distanceSquared(second.getLocation()) <= range * range;
    }

    /** 스킬로 일으킨다. 가까운 사람부터. 일으킨 사람이 없으면 false. */
    public boolean reviveNear(Player caster, double range, double healthPercent) {
        Member nearest = falls.keySet().stream().map(run::member).filter(member -> member.player() != null && isNear(caster, member.player(), range))
                .min(Comparator.comparingDouble(member -> caster.getLocation().distanceSquared(member.player().getLocation()))).orElse(null);
        if (nearest == null) return false;
        revive(nearest, healthPercent);
        run.broadcast("§a" + caster.getName() + "님이 " + nearest.name() + "님을 일으켰습니다.");
        return true;
    }

    private void revive(Member member, double healthPercent) {
        Player player = member.player();
        stand(member, player);
        player.setHealth(Math.max(1, player.getAttribute(Attribute.MAX_HEALTH).getValue() * healthPercent / 100));
        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0), 30, 0.4, 0.8, 0.4, 0.1);
        player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 0.6f, 1.4f);
    }

    /** 다시 싸울 수 있게 한다. 체력은 바꾸지 않는다. */
    void stand(Member member, Player player) {
        drop(member.id());
        member.state = Member.State.ALIVE;
        player.removePotionEffect(PotionEffectType.GLOWING);
        player.removePotionEffect(PotionEffectType.DARKNESS);
        player.setFireTicks(0);
        if (player.getGameMode() == GameMode.SPECTATOR) {
            // 이미 다른 월드로 옮겨진 사람을 던전으로 다시 데려오지 않는다
            if (player.getWorld().equals(run.home().getWorld())) run.teleportHome(player);
            player.setGameMode(GameMode.ADVENTURE);
        }
        run.services().parties().setMemberState(member.id(), MemberState.NORMAL);
    }

    /** 이번 도전에서는 관전만 한다. */
    void eliminate(Member member) {
        drop(member.id());
        member.state = Member.State.OUT;
        Player player = member.player();
        if (player == null) return;
        Location location = player.getLocation();
        player.getWorld().spawnParticle(Particle.DUST, location.clone().add(0, 1, 0), 30, 0.4, 0.8, 0.4, new Particle.DustOptions(Color.GRAY, 1.5f));
        player.setGameMode(GameMode.SPECTATOR);
        run.services().parties().setMemberState(member.id(), MemberState.SPECTATING);
        player.sendTitle("", "§7이번 도전이 끝날 때까지 관전합니다", 5, 50, 10);
    }

    /** 표시만 치운다. */
    void drop(UUID id) {
        Fall fall = falls.remove(id);
        if (fall != null) fall.label.remove();
    }

    void clear() {
        List.copyOf(falls.keySet()).forEach(this::drop);
    }
}
