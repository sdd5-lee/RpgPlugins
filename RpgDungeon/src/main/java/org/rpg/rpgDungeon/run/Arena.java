package org.rpg.rpgDungeon.run;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.content.Settings;
import org.rpg.rpgMob.api.SpawnOptions;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;

/** 보스와 싸우는 자리. 던전의 방({@link Run})이거나 완드로 소환한 보스의 둘레({@link FieldBoss})다. */
public abstract class Arena {

    protected final Services services;
    protected final Settings settings;
    protected final Map<UUID, Member> members = new LinkedHashMap<>();
    protected final Map<UUID, LivingEntity> mobs = new LinkedHashMap<>();
    protected final TempBlocks blocks = new TempBlocks();
    /** 보스를 마지막으로 때린 유저의 이름. 아직 살아 있거나 유저가 잡은 것이 아니면 null. */
    private String finisher;
    protected final BossBar bar = Bukkit.createBossBar("", BarColor.RED, BarStyle.SOLID);

    protected Arena(Services services) {
        this.services = services;
        this.settings = services.content().settings();
        bar.setVisible(false);
    }

    /** 로그에 적을 이름. */
    protected abstract String label();

    /** 지금 하는 단계. 싸우는 중이 아니면 null. */
    public abstract Stage stage();

    public abstract Location center();

    /** 정해 둔 자리. 정하지 않았으면 비어 있다. */
    public abstract List<Location> spots(String name);

    public abstract boolean contains(Location location);

    /** 싸움을 시작할 때의 인원. */
    public abstract int players();

    /** @param reason 비어 있으면 알리지 않는다 */
    public abstract void fail(String reason);

    /** 상자가 나올 자리. 보스가 쓰러진 곳이다. */
    public abstract void setChestPlace(Location location);

    // ==========================================
    // 몬스터
    // ==========================================

    /**
     * 여기서 싸울 몬스터를 부른다. 보상과 처치 기록은 없다.
     *
     * @return 부르지 못했으면 null
     */
    public LivingEntity spawn(String mob, Location location, int level, double health) {
        LivingEntity entity;
        try {
            entity = services.mobs().spawn(mob, location, level, new SpawnOptions(health, false));
        } catch (IllegalArgumentException e) {
            services.plugin().getLogger().log(Level.WARNING, label() + ": " + e.getMessage());
            return null;
        }
        if (entity == null) return null;
        entity.setRemoveWhenFarAway(false);
        mobs.put(entity.getUniqueId(), entity);
        return entity;
    }

    public boolean isMob(Entity entity) {
        return mobs.containsKey(entity.getUniqueId());
    }

    public Collection<LivingEntity> mobs() {
        return Collections.unmodifiableCollection(mobs.values());
    }

    public void died(LivingEntity entity) {
        Stage stage = stage();
        if (mobs.remove(entity.getUniqueId()) != null && stage != null) stage.died(entity);
    }

    // ==========================================
    // 유저
    // ==========================================

    public Member member(Player player) {
        return members.get(player.getUniqueId());
    }

    public Member member(UUID id) {
        return members.get(id);
    }

    public Collection<Member> members() {
        return Collections.unmodifiableCollection(members.values());
    }

    /** 접속해 있는 모두. */
    public List<Player> online() {
        return members.values().stream().map(Member::player).filter(Objects::nonNull).toList();
    }

    /** 쓰러지지 않고 싸우는 사람. */
    public List<Player> standing() {
        return members.values().stream().filter(Member::standing).map(Member::player).toList();
    }

    /** 공격하고 스킬을 쓰고 장치를 만질 수 있는지. 여기에 있는 사람에게만 묻는다. */
    public boolean canAct(Player player) {
        return member(player).canAct();
    }

    /** @return 여기서 맡아 처리했으면 true */
    public boolean click(Player player, Block block) {
        Stage stage = stage();
        return stage != null && canAct(player) && stage.click(player, block);
    }

    /** 엔티티를 누르거나 때렸다. */
    public boolean touch(Player player, Entity entity) {
        Stage stage = stage();
        return stage != null && canAct(player) && stage.touch(player, entity);
    }

    /** 여기에 있는 사람에게만 막대를 보여 준다. */
    public void updateViewers(BossBar shown) {
        for (Player viewer : shown.getPlayers()) if (member(viewer) == null) shown.removePlayer(viewer);
        online().forEach(shown::addPlayer);
    }

    public void broadcast(String message) {
        online().forEach(player -> player.sendMessage(Text.PREFIX + message));
    }

    public void title(String title, String subtitle, int ticks) {
        online().forEach(player -> player.sendTitle(title, subtitle, 5, ticks, 10));
    }

    /** 보스가 쓰러졌다. */
    public void setFinisher(Player player) {
        finisher = player == null ? null : player.getName();
    }

    /** 보스가 쓰러진 화면을 보여 준다. */
    protected void celebrate(String title, String subtitle) {
        for (Player player : online()) {
            player.sendTitle("§6" + title, finisher == null ? "§e" + subtitle : "§f마지막 일격 §e" + finisher, 10, 60, 20);
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
        }
    }

    /** 채팅에 붙이는 마지막 일격. 모르면 비어 있다. */
    protected String finisherText() {
        return finisher == null ? "" : " §f마지막 일격: §e" + finisher;
    }

    // ==========================================
    // 조회
    // ==========================================

    public Services services() {
        return services;
    }

    public Settings settings() {
        return settings;
    }

    public TempBlocks blocks() {
        return blocks;
    }

    public BossBar bar() {
        return bar;
    }
}
