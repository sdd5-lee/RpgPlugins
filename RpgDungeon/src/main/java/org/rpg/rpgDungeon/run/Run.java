package org.rpg.rpgDungeon.run;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.api.MemberState;
import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.boss.WaveStage;
import org.rpg.rpgDungeon.content.Boss;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.content.Point;
import org.rpg.rpgDungeon.content.Room;
import org.rpg.rpgDungeon.puzzle.PuzzleStage;
import org.rpg.rpgDungeon.reward.LootChest;
import org.rpg.rpgDungeon.reward.RewardService;
import org.rpg.rpgDungeon.room.Slot;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 파티 하나가 들어가 있는 던전. 설정은 열 때 읽은 것을 끝까지 쓴다. */
public final class Run extends Arena {

    public enum State {
        /** 환영에게 말을 걸기를 기다린다. */
        WAITING("준비 중"),
        SUMMONING("곧 시작"),
        PLAYING("도전 중"),
        CLEARED("해냄"),
        FAILED("실패");

        private final String displayName;

        State(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }
    }

    private static final int SECOND = 20;
    private static final int CHECK_TICKS = 10;
    /** 실패한 뒤 다시 준비되기까지. */
    private static final int FAIL_TICKS = 60;

    private final RewardService rewards;
    private final Passage passage;
    private final int number;
    private final Dungeon dungeon;
    private final Room room;
    private final Boss boss;
    private final Slot slot;
    private final boolean puzzle;
    private final boolean test;
    /** 혼자 들어왔으면 null. */
    private UUID party;

    private final List<Stage> stages = new ArrayList<>();
    private final Downs downs;
    private final Summoner summoner;
    private final BossBar clock = Bukkit.createBossBar("", BarColor.WHITE, BarStyle.SOLID);
    private LootChest chest;
    /** 정하지 않았으면 null이고 가운데에 놓는다. */
    private Location chestPlace;
    private State state = State.WAITING;
    /** 지금 상태가 된 뒤 지난 시간(틱). */
    private int time;
    private int players;
    private boolean closed;

    Run(Services services, RewardService rewards, Passage passage, int number, Dungeon dungeon, Slot slot, UUID party, boolean puzzle, boolean test) {
        super(services);
        this.rewards = rewards;
        this.passage = passage;
        this.number = number;
        this.dungeon = dungeon;
        this.room = slot.room();
        this.boss = dungeon.boss() == null ? null : services.content().bosses().get(dungeon.boss());
        this.slot = slot;
        this.party = party;
        this.puzzle = puzzle;
        this.test = test;
        this.downs = new Downs(this, settings.downed());
        this.summoner = new Summoner(this, settings.summoner());
        clock.setVisible(false);
        summoner.appear();
    }

    // ==========================================
    // 들어오고 나가기
    // ==========================================

    void enter(Player player) {
        Member member = new Member(player);
        members.put(player.getUniqueId(), member);
        passage.enter(player, home());
        showBars(player);
        player.sendTitle("§d" + dungeon.name(), summoner.isPresent() ? "§7가운데의 환영에게 말을 걸면 시작합니다" : "", 10, 60, 20);
        services.parties().setMemberState(player.getUniqueId(), MemberState.NORMAL);
    }

    /** 스스로 나가거나 파티에서 나갔다. */
    void leave(Player player) {
        forget(player);
        passage.leave(player);
        closeIfEmpty();
    }

    /** 다른 플러그인이나 관리자가 다른 곳으로 옮겼다. */
    void movedAway(Player player) {
        forget(player);
        passage.restore(player);
        player.sendMessage(Text.PREFIX + "던전에서 나왔습니다.");
        closeIfEmpty();
    }

    private void forget(Player player) {
        Member member = members.remove(player.getUniqueId());
        downs.drop(member.id());
        if (member.state != Member.State.ALIVE) downs.stand(member, player);
        if (chest != null) chest.leave(member.id());
        bar.removePlayer(player);
        clock.removePlayer(player);
        services.parties().setMemberState(member.id(), MemberState.NORMAL);
    }

    /** 접속이 끊긴 채 자리 시간이 지났거나 접속이 끊긴 사이에 파티에서 나갔다. 다음에 접속하면 들어온 자리로 돌아간다. */
    void expire(UUID id) {
        members.remove(id);
        downs.drop(id);
        if (chest != null) chest.leave(id);
        closeIfEmpty();
    }

    void quit(Player player) {
        Member member = members.get(player.getUniqueId());
        member.awayTime = 1;
        bar.removePlayer(player);
        clock.removePlayer(player);
    }

    void rejoin(Player player) {
        Member member = members.get(player.getUniqueId());
        member.awayTime = 0;
        showBars(player);
        if (state != State.PLAYING) {
            passage.unrestrict(player);
            downs.stand(member, player);
            player.setGameMode(GameMode.ADVENTURE); // 서버 설정에 따라 접속할 때 기본 모드로 바뀐다
            return;
        }
        if (member.state != Member.State.ALIVE || !member.fighting) {
            downs.eliminate(member);
            return;
        }
        player.setGameMode(GameMode.ADVENTURE);
        player.sendMessage(Text.PREFIX + "도전을 이어서 합니다.");
    }

    private void closeIfEmpty() {
        if (members.isEmpty()) close();
    }

    private void showBars(Player player) {
        bar.addPlayer(player);
        clock.addPlayer(player);
    }

    // ==========================================
    // 시작
    // ==========================================

    /** 환영에게 말을 걸었다. */
    void talk(Player player) {
        if (state != State.WAITING) return;
        if (!isLeader(player)) {
            services.core().sendNotice(player, Text.PREFIX + "파티장이 말을 걸면 시작합니다.");
            return;
        }
        String problem = startProblem();
        if (problem != null) {
            services.core().sendNotice(player, Text.PREFIX + "§c" + problem);
            return;
        }
        if (party != null) services.parties().lock(party, "던전에서 도전 중");
        if (chest != null) chest.close();
        chest = null;
        change(State.SUMMONING);
        summoner.speak();
    }

    private String startProblem() {
        if (test) return null;
        int present = online().size();
        if (present < dungeon.minPlayers()) return "모두 모이지 않았습니다. " + dungeon.minPlayers() + "명부터 시작할 수 있습니다. (지금 " + present + "명)";
        return null;
    }

    /** 파티장. 파티장이 여기 없으면 먼저 들어온 사람. */
    private boolean isLeader(Player player) {
        UUID leader = party == null ? null : services.parties().getPartyById(party).map(view -> view.leader()).orElse(null);
        if (leader == null || !members.containsKey(leader) || Bukkit.getPlayer(leader) == null) leader = online().getFirst().getUniqueId();
        return player.getUniqueId().equals(leader);
    }

    private void start() {
        summoner.vanish();
        members.values().forEach(member -> member.reset(member.player() != null));
        players = online().size();
        stages.clear();
        if (puzzle) {
            stages.add(PuzzleStage.create(this, dungeon.puzzle()));
        } else {
            if (!dungeon.waves().isEmpty()) stages.add(new WaveStage(this, dungeon.waves()));
            if (boss != null) stages.add(new BossFight(this, boss));
        }
        change(State.PLAYING);
        if (boss != null && boss.debuff() != null && !puzzle) online().forEach(player -> passage.restrict(player, boss.debuff(), boss.debuffTier()));
        clock.setVisible(dungeon.time() > 0);
        if (!stages.getFirst().start()) cancel();
    }

    /** 몬스터를 부르지 못하는 것처럼 우리 쪽 문제로 이어 갈 수 없다. */
    private void cancel() {
        services.plugin().getLogger().warning("던전 " + dungeon.id() + "의 몬스터를 부르지 못했습니다. /던전관리 확인으로 살펴봐 주세요.");
        fail("문제가 생겨 도전을 멈췄습니다. 관리자에게 알려 주세요.");
    }

    // ==========================================
    // 매 틱
    // ==========================================

    void tick() {
        time++;
        countAway();
        if (closed) return;
        if (time % CHECK_TICKS == 0) checkBounds();
        if (chest != null && !chest.tick()) chest = null;
        switch (state) {
            case WAITING -> {
                summoner.tick();
                if (time >= settings.idleTime()) {
                    broadcast("오랫동안 시작하지 않아 던전을 닫습니다.");
                    close();
                }
            }
            case SUMMONING -> {
                int left = settings.summoner().time() - time;
                if (online().isEmpty()) {
                    fail("");
                } else if (left <= 0) {
                    start();
                } else if (left % SECOND == 0) {
                    online().forEach(player -> {
                        player.sendTitle("§d" + left / SECOND, "", 0, SECOND + 5, 0);
                        player.playSound(player.getLocation(), Sound.BLOCK_BELL_RESONATE, 0.6f, 1.6f - left / SECOND * 0.05f);
                    });
                    summoner.gather();
                }
            }
            case PLAYING -> play();
            case FAILED -> {
                if (time >= FAIL_TICKS) prepareAgain();
            }
            case CLEARED -> afterClear();
        }
    }

    private void play() {
        downs.tick();
        if (standing().isEmpty()) {
            fail("모두 쓰러졌습니다.");
            return;
        }
        if (dungeon.time() > 0) {
            int left = dungeon.time() - time;
            if (left <= 0) {
                fail("시간이 다 되었습니다.");
                return;
            }
            clock.setProgress((double) left / dungeon.time());
            if (time % SECOND == 0) clock.setTitle("§f남은 시간 " + Text.time(left));
        }
        Stage stage = stages.getFirst();
        if (!stage.tick() || state != State.PLAYING) return;
        stage.stop();
        stages.removeFirst();
        if (stages.isEmpty()) clear();
        else if (!stages.getFirst().start()) cancel();
    }

    private void countAway() {
        for (Member member : List.copyOf(members.values())) {
            if (member.awayTime > 0 && member.awayTime++ >= settings.awaySeconds() * SECOND) expire(member.id());
        }
    }

    /** 방 밖으로 나간 유저와 몬스터를 되돌린다. */
    private void checkBounds() {
        for (Player player : online()) if (!player.isDead() && !slot.contains(player.getLocation())) teleportHome(player);
        for (LivingEntity mob : mobs.values()) if (mob.isValid() && !slot.contains(mob.getLocation())) mob.teleport(center());
    }

    // ==========================================
    // 끝
    // ==========================================

    private void clear() {
        int taken = time;
        Location place = chestPlace != null ? chestPlace : center();
        finishPlay();
        change(State.CLEARED);
        members.values().forEach(member -> {
            Player player = member.player();
            if (player != null && member.state != Member.State.ALIVE) downs.stand(member, player);
        });
        for (Player player : online()) {
            player.sendTitle("§6" + dungeon.name(), "§e해냈습니다", 10, 60, 20);
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
        }
        broadcast("§e" + (boss == null || puzzle ? dungeon.name() + "을(를) 해냈습니다. " : boss.name() + "을(를) 쓰러뜨렸습니다. ") + Text.time(taken));
        chest = new LootChest(services, settings.rewards(), dungeon.name(), place);
        rewards.settle(this, chest);
        if (dungeon.kind() != Dungeon.Kind.BOSS) broadcast("§7" + Text.time(settings.rewards().lootTime()) + " 뒤에 돌아갑니다. 먼저 나가려면 /던전 나가기");
    }

    @Override
    public void setChestPlace(Location location) {
        chestPlace = location;
    }

    private void afterClear() {
        // 불씨와 시험은 한 번 끝내면 다시 할 일이 없다
        if (dungeon.kind() == Dungeon.Kind.BOSS) {
            if (time >= settings.rewards().againTime()) prepareAgain();
        } else if (time >= settings.rewards().lootTime()) {
            close();
        }
    }

    @Override
    public void fail(String reason) {
        if (state != State.PLAYING && state != State.SUMMONING) return;
        boolean played = state == State.PLAYING;
        finishPlay();
        change(State.FAILED);
        if (reason.isEmpty()) return;
        broadcast("§c" + reason);
        if (played) online().forEach(player -> player.sendTitle("§c실패", "§7" + reason, 5, 50, 10));
    }

    private void finishPlay() {
        if (!stages.isEmpty() && state == State.PLAYING) stages.getFirst().stop();
        stages.clear();
        mobs.values().forEach(Entity::remove);
        mobs.clear();
        blocks.restore();
        downs.clear();
        bar.setVisible(false);
        clock.setVisible(false);
        for (Member member : members.values()) {
            member.setHeld(false);
            member.setCarrying(false);
        }
        online().forEach(passage::unrestrict);
        if (party != null) services.parties().unlock(party);
    }

    private void prepareAgain() {
        boolean failed = state == State.FAILED;
        change(State.WAITING);
        chestPlace = null;
        for (Player player : online()) {
            Member member = member(player);
            if (failed) teleportHome(player);
            if (member.state != Member.State.ALIVE) downs.stand(member, player);
            if (!failed) continue;
            player.setHealth(player.getAttribute(Attribute.MAX_HEALTH).getValue());
            player.setFoodLevel(20);
        }
        members.values().forEach(member -> member.state = Member.State.ALIVE);
        summoner.appear();
        broadcast("§7환영에게 말을 걸면 다시 도전합니다. 나가려면 /던전 나가기");
    }

    /** 모두 돌려보내고 공간을 비운다. */
    void close() {
        if (closed) return;
        closed = true;
        finishPlay();
        summoner.vanish();
        if (chest != null) chest.close();
        for (Player player : online()) {
            forget(player);
            passage.leave(player);
        }
        members.clear();
        bar.removeAll();
        clock.removeAll();
        returnDroppedItems();
    }

    /** 유저가 바닥에 버린 아이템. 공간을 치우면 사라지므로 버린 사람의 보관함에 넣는다. */
    private void returnDroppedItems() {
        for (Item item : slot.world().getEntitiesByClass(Item.class)) {
            if (item.getThrower() == null || !slot.contains(item.getLocation())) continue;
            services.core().storeItems(item.getThrower(), List.of(item.getItemStack()), dungeon.name());
            item.remove();
        }
    }

    private void change(State next) {
        state = next;
        time = 0;
    }

    // ==========================================
    // 전투
    // ==========================================

    @Override
    protected String label() {
        return "던전 " + dungeon.id();
    }

    @Override
    public Stage stage() {
        return state == State.PLAYING && !stages.isEmpty() ? stages.getFirst() : null;
    }

    /** @param cause 무엇에 맞았는지. 예: "린드부름의 꼬리 쓸기에 맞았습니다." */
    public void knockDown(Player player, String cause) {
        Member member = member(player);
        if (state != State.PLAYING || member.state != Member.State.ALIVE) return;
        downs.add(member, player);
        player.sendMessage(Text.PREFIX + "§c쓰러졌습니다. §f" + cause);
        broadcast("§c" + member.name() + "님이 쓰러졌습니다.");
    }

    /** 정말로 죽었다가 살아났다. */
    void respawned(Player player) {
        if (state == State.PLAYING && member(player).state != Member.State.OUT) downs.eliminate(member(player));
    }

    // ==========================================
    // 유저의 행동
    // ==========================================

    @Override
    public boolean touch(Player player, Entity entity) {
        if (summoner.is(entity)) {
            talk(player);
            return true;
        }
        if (super.touch(player, entity)) return true;
        return chest != null && chest.click(player, entity);
    }

    // ==========================================
    // 조회
    // ==========================================

    void teleportHome(Player player) {
        passage.teleport(player, home());
    }

    /** 들어왔을 때 서는 자리. */
    public Location home() {
        return slot.at(room.entrance());
    }

    @Override
    public Location center() {
        return slot.at(room.center());
    }

    @Override
    public List<Location> spots(String name) {
        List<Point> points = name == null ? null : room.spots().get(name);
        return points == null ? List.of() : points.stream().map(slot::at).toList();
    }

    @Override
    public boolean contains(Location location) {
        return slot.contains(location);
    }

    @Override
    public int players() {
        return players;
    }

    public Dungeon dungeon() {
        return dungeon;
    }

    /** 보스가 없거나 퍼즐로 들어왔으면 null. */
    public Boss boss() {
        return puzzle ? null : boss;
    }

    public Downs downs() {
        return downs;
    }

    public State state() {
        return state;
    }

    public int number() {
        return number;
    }

    UUID party() {
        return party;
    }

    /** 파티가 사라져서 남은 한 사람이 이어서 한다. */
    void becomeSolo() {
        party = null;
    }

    boolean isClosed() {
        return closed;
    }

    Slot slot() {
        return slot;
    }

    boolean isTest() {
        return test;
    }
}
