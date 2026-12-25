package org.rpg.rpgCore.core;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.ClaimResult;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.Entry;
import org.rpg.rpgCore.api.ItemSource;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.FileSaver;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.SettingsPage;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 유저 데이터, 보상, 보관함을 맡는다. 메인 스레드에서만 쓴다. */
public final class CoreService implements RpgCoreApi {

    private static final long NOTICE_INTERVAL = 3_000_000_000L;

    private final Plugin plugin;
    private final Logger logger;
    private final PlayerStore store;
    private final CombatTracker combat;
    private final Registry registry = new Registry();
    private final FileSaver configs;
    private final Map<String, SettingsPage> pages = new TreeMap<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();
    /** 저장이 끝나기를 기다리는 일. 요청한 순서대로다. */
    private final List<Pending> pending = new ArrayList<>();
    private final Map<UUID, Map<String, Long>> notices = new HashMap<>();
    /** 접속하지 않은 유저의 파일을 바꿨을 때 알린다. */
    private final OfflineChangeListener offlineChange;

    public interface OfflineChangeListener {
        void changed(UUID uuid);
    }

    private static final class Pending {
        private final UUID uuid;
        private final CompletableFuture<Boolean> saved;
        private final Runnable onSaved;
        private final Runnable onFailed;

        private Pending(UUID uuid, CompletableFuture<Boolean> saved, Runnable onSaved, Runnable onFailed) {
            this.uuid = uuid;
            this.saved = saved;
            this.onSaved = onSaved;
            this.onFailed = onFailed;
        }
    }

    CoreService(Plugin plugin, PlayerStore store, CombatTracker combat, FileSaver configs, OfflineChangeListener offlineChange) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.store = store;
        this.combat = combat;
        this.configs = configs;
        this.offlineChange = offlineChange;
        BuiltIns.register(this);
    }

    // ==========================================
    // 접속과 저장
    // ==========================================

    void join(Player player, PlayerData data) {
        players.put(player.getUniqueId(), data);
    }

    void quit(Player player) {
        finishPending(player.getUniqueId());
        PlayerData data = players.remove(player.getUniqueId());
        notices.remove(player.getUniqueId());
        if (data != null && data.dirty) store.save(player.getUniqueId(), data);
    }

    boolean isLoaded(UUID uuid) {
        return players.containsKey(uuid);
    }

    private PlayerData data(Player player) {
        PlayerData data = players.get(player.getUniqueId());
        if (data == null) throw new IllegalStateException("유저 데이터를 아직 불러오지 않았습니다: " + player.getName());
        return data;
    }

    void saveDirty() {
        players.forEach((uuid, data) -> {
            if (!data.dirty) return;
            data.dirty = false;
            store.save(uuid, data).thenAccept(saved -> {
                if (!saved) data.dirty = true;
            });
        });
    }

    @Override
    public ConfigurationSection getData(Player player, String module) {
        return data(player).module(module);
    }

    @Override
    public void markChanged(Player player) {
        data(player).dirty = true;
    }

    @Override
    public void saveThen(Player player, Runnable onSaved, Runnable onFailed) {
        UUID uuid = player.getUniqueId();
        PlayerData data = data(player);
        data.dirty = false;
        Pending task = new Pending(uuid, store.save(uuid, data), onSaved, () -> {
            data.dirty = true;
            onFailed.run();
        });
        pending.add(task);
        task.saved.thenRun(() -> {
            // 꺼지는 중이면 onDisable이 남은 일을 끝낸다
            if (!plugin.isEnabled()) return;
            try {
                Bukkit.getScheduler().runTask(plugin, () -> finish(task));
            } catch (IllegalStateException | org.bukkit.plugin.IllegalPluginAccessException e) {
                logger.fine("서버가 꺼지는 중이라 남은 일을 종료 과정에서 처리합니다.");
            }
        });
    }

    /** 이미 끝난 일이면 아무것도 하지 않는다. 저장이 끝나지 않았으면 기다린다. */
    private void finish(Pending task) {
        if (!pending.remove(task)) return;
        try {
            (task.saved.join() ? task.onSaved : task.onFailed).run();
        } catch (RuntimeException e) {
            logger.log(Level.SEVERE, "저장한 뒤의 일을 처리하지 못했습니다: " + task.uuid, e);
        }
    }

    /** 유저가 나가기 전에 남은 지급을 끝낸다. */
    void finishPending(UUID uuid) {
        while (true) {
            Pending next = null;
            for (Pending task : pending) {
                if (task.uuid.equals(uuid)) {
                    next = task;
                    break;
                }
            }
            if (next == null) return;
            finish(next);
        }
    }

    // ==========================================
    // 조건과 보상
    // ==========================================

    @Override
    public void registerCondition(EntryType type, Function<Entry, Condition> factory) {
        registry.condition(type, factory);
    }

    @Override
    public Collection<EntryType> conditionTypes() {
        return registry.conditionTypes();
    }

    @Override
    public ConditionSet parseConditions(List<?> raw) {
        return registry.parseConditions(raw);
    }

    @Override
    public void registerReward(EntryType type, Function<Entry, Reward> factory) {
        registry.reward(type, factory);
    }

    @Override
    public Collection<EntryType> rewardTypes() {
        return registry.rewardTypes();
    }

    @Override
    public RewardSet parseRewards(List<?> raw) {
        return registry.parseRewards(raw);
    }

    @Override
    public boolean hasClaimed(Player player, String source) {
        return data(player).claims.containsKey(source);
    }

    /** 받은 출처와 시각(밀리초). */
    public Map<String, Long> claims(Player player) {
        return Collections.unmodifiableMap(data(player).claims);
    }

    /** 테스트용. 받은 기록을 지워 다시 받을 수 있게 한다. */
    public boolean forgetClaim(Player player, String source) {
        PlayerData data = data(player);
        if (data.claims.remove(source) == null) return false;
        data.dirty = true;
        return true;
    }

    @Override
    public ClaimResult claimOnce(Player player, String source, String origin, RewardSet rewards) {
        if (source == null || source.isBlank()) throw new IllegalArgumentException("보상의 출처가 필요합니다.");
        PlayerData data = data(player);
        // 저장이 끝나기 전에 다시 요청해도 여기서 거절된다
        if (data.claims.putIfAbsent(source, System.currentTimeMillis()) != null) {
            sendNotice(player, "§c[보상] 이미 받은 보상입니다.");
            return ClaimResult.ALREADY_CLAIMED;
        }
        String who = player.getUniqueId() + " " + player.getName() + " " + source;
        store.log("시작 " + who);
        saveThen(player, () -> {
            deliver(player, source, origin, rewards);
            store.log("완료 " + who);
        }, () -> {
            data.claims.remove(source);
            store.log("실패 " + who);
            player.sendMessage("§c[보상] 저장하지 못해 보상을 주지 않았습니다. 잠시 후 다시 시도해 주세요.");
        });
        return ClaimResult.ACCEPTED;
    }

    @Override
    public void giveRewards(Player player, RewardSet rewards, String origin) {
        if (rewards.needsSource()) throw new IllegalArgumentException("출처가 있어야 줄 수 있는 보상이 들어 있습니다.");
        String who = player.getUniqueId() + " " + player.getName() + " (" + origin + ")";
        store.log("시작 " + who);
        deliver(player, null, origin, rewards);
        store.log("완료 " + who);
    }

    private void deliver(Player player, String source, String origin, RewardSet rewards) {
        List<ItemStack> items = new ArrayList<>();
        Reward.Context context = new Reward.Context() {
            @Override
            public String source() {
                return source;
            }

            @Override
            public void addItem(ItemStack item) {
                items.add(item);
            }
        };
        for (Reward reward : rewards.rewards()) {
            try {
                reward.give(player, context);
            } catch (RuntimeException e) {
                logger.log(Level.SEVERE, player.getName() + "의 보상 하나를 주지 못했습니다. (" + (source == null ? origin : source) + ")", e);
                store.log("오류 " + player.getUniqueId() + " " + player.getName() + " " + (source == null ? origin : source) + ": " + e.getMessage());
            }
        }
        giveItems(player, items, origin);
        // 받은 기록은 남았는데 인벤토리는 저장되지 않은 채로 서버가 꺼지는 틈을 줄인다
        if (source != null && !items.isEmpty()) player.saveData();
    }

    // ==========================================
    // 아이템과 보관함
    // ==========================================

    @Override
    public void registerItems(String namespace, ItemSource source) {
        registry.items(namespace, source);
    }

    @Override
    public List<ItemStack> createItems(String id, int amount) {
        return registry.create(id, amount);
    }

    @Override
    public String findItemId(ItemStack item) {
        return registry.findId(item);
    }

    @Override
    public int countItems(Player player, String id) {
        return registry.count(player, id);
    }

    @Override
    public boolean takeItems(Player player, String id, int amount) {
        return registry.take(player, id, amount);
    }

    @Override
    public void giveItems(Player player, Collection<ItemStack> items, String origin) {
        List<ItemStack> left = insert(player, split(items));
        if (left.isEmpty()) return;
        addMail(player, toMail(left, origin));
        int amount = left.stream().mapToInt(ItemStack::getAmount).sum();
        player.sendMessage("§e[보관함] §f" + (player.isDead() ? "지금 받을 수 없어서 " : "인벤토리가 가득 차서 ")
                + amount + "개를 보관함에 넣었습니다. §7/보관함");
    }

    /** 보관함에 넣고 바로 저장한다. */
    private void addMail(Player player, List<Mail> mails) {
        PlayerData data = data(player);
        data.mailbox.addAll(mails);
        data.dirty = false;
        store.save(player.getUniqueId(), data).thenAccept(saved -> {
            if (!saved) data.dirty = true; // 메모리에는 남아 있으므로 다음 자동 저장 때 다시 시도한다
        });
    }

    @Override
    public void storeItems(UUID uuid, Collection<ItemStack> items, String origin) {
        List<Mail> mails = toMail(split(items), origin);
        if (mails.isEmpty()) return;
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && isLoaded(uuid)) {
            addMail(player, mails);
            return;
        }
        store.addMail(uuid, mails).thenAccept(saved -> {
            if (!saved) store.log("실패 " + uuid + " 보관함에 " + mails.size() + "칸을 넣지 못함 (" + origin + ")");
        });
        // 요청을 넣은 뒤에 알려야, 그사이 접속하던 유저가 예전 내용을 쓰지 않는다
        offlineChange.changed(uuid);
    }

    private static List<Mail> toMail(List<ItemStack> items, String origin) {
        long now = System.currentTimeMillis();
        return items.stream().map(item -> Mail.of(item, origin, now)).toList();
    }

    /** 원본을 바꾸지 않도록 복사하고, 최대 개수를 넘는 묶음은 나눈다. */
    private static List<ItemStack> split(Collection<ItemStack> items) {
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir()) continue;
            int size = Math.max(1, item.getMaxStackSize());
            for (int left = item.getAmount(); left > 0; left -= size) {
                ItemStack part = item.clone();
                part.setAmount(Math.min(size, left));
                result.add(part);
            }
        }
        return result;
    }

    /** 인벤토리에 넣고 들어가지 않은 것을 돌려준다. 죽은 유저에게 넣으면 사라질 수 있어 모두 돌려준다. */
    private static List<ItemStack> insert(Player player, List<ItemStack> items) {
        if (player.isDead()) return items;
        List<ItemStack> left = new ArrayList<>();
        for (ItemStack item : items) left.addAll(player.getInventory().addItem(item).values());
        return left;
    }

    public List<Mail> mailbox(Player player) {
        return Collections.unmodifiableList(data(player).mailbox);
    }

    /**
     * 보관함에서 꺼낸다. 목록에서 먼저 빼고 저장한 뒤에 인벤토리에 넣어서, 서버가 갑자기 꺼져도 복제되지 않는다.
     *
     * @param done 끝나거나 거절된 뒤에 할 일
     */
    public void takeMail(Player player, List<Mail> wanted, Runnable done) {
        PlayerData data = data(player);
        List<Mail> taken = fitting(player, wanted.stream().filter(data.mailbox::contains).toList());
        if (taken.isEmpty()) {
            sendNotice(player, "§c[보관함] 인벤토리에 자리가 없거나 받을 수 있는 아이템이 없습니다.");
            done.run();
            return;
        }
        List<Mail> before = List.copyOf(data.mailbox);
        data.mailbox.removeAll(taken);
        String who = player.getUniqueId() + " " + player.getName() + " 보관함에서 " + taken.size() + "칸";
        store.log("시작 " + who);
        saveThen(player, () -> {
            List<Mail> returned = new ArrayList<>();
            for (Mail mail : taken) {
                for (ItemStack left : insert(player, List.of(mail.item(logger)))) returned.add(Mail.of(left, mail.origin(), mail.time()));
            }
            player.saveData();
            if (!returned.isEmpty()) addMail(player, returned);
            store.log("완료 " + who + (returned.isEmpty() ? "" : ", 남아서 " + returned.size() + "칸을 되돌림"));
            done.run();
        }, () -> {
            // 그사이 새로 들어온 것은 뒤에 남기고, 뺀 것을 원래 자리로 되돌린다
            List<Mail> restored = new ArrayList<>(before);
            restored.removeIf(mail -> !taken.contains(mail) && !data.mailbox.contains(mail));
            for (Mail mail : data.mailbox) if (!restored.contains(mail)) restored.add(mail);
            data.mailbox.clear();
            data.mailbox.addAll(restored);
            store.log("실패 " + who);
            player.sendMessage("§c[보관함] 저장하지 못해 아이템을 꺼내지 않았습니다. 잠시 후 다시 시도해 주세요.");
            done.run();
        });
    }

    /** 하나라도 들어가는 칸만 고른다. 인벤토리를 복사해서 미리 넣어 본다. */
    private List<Mail> fitting(Player player, List<Mail> mails) {
        if (player.isDead()) return List.of();
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) if (contents[i] != null) contents[i] = contents[i].clone();
        Inventory copy = Bukkit.createInventory(null, contents.length);
        copy.setContents(contents);
        List<Mail> result = new ArrayList<>();
        for (Mail mail : mails) {
            ItemStack item = mail.item(logger);
            if (item == null) continue;
            int amount = item.getAmount();
            int left = copy.addItem(item).values().stream().mapToInt(ItemStack::getAmount).sum();
            if (left < amount) result.add(mail);
        }
        return result;
    }

    // ==========================================
    // 게임 안에서 설정 고치기
    // ==========================================

    @Override
    public ConfigFile openConfig(Path file, ConfigFile.Reader reader) {
        return new ConfigFile(file, configs, reader);
    }

    @Override
    public void registerSettings(SettingsPage page) {
        pages.put(page.id(), page);
    }

    public Collection<SettingsPage> settingsPages() {
        return Collections.unmodifiableCollection(pages.values());
    }

    @Override
    public void openSettings(Player player, String id) {
        SettingsPage page = pages.get(id);
        if (page == null) player.sendMessage("§c[설정] 설정 창이 없는 플러그인입니다: " + id);
        else if (!player.hasPermission(page.permission())) player.sendMessage("§c[설정] 열 권한이 없습니다.");
        else page.opener().open(player, null);
    }

    // ==========================================
    // 전투와 안내
    // ==========================================

    @Override
    public boolean isInCombat(Player player) {
        return combat.secondsLeft(player) > 0;
    }

    @Override
    public int combatSecondsLeft(Player player) {
        return combat.secondsLeft(player);
    }

    @Override
    public void sendNotice(Player player, String message) {
        long now = System.nanoTime();
        Map<String, Long> sent = notices.computeIfAbsent(player.getUniqueId(), uuid -> new HashMap<>());
        sent.values().removeIf(time -> now - time >= NOTICE_INTERVAL);
        if (sent.putIfAbsent(message, now) == null) player.sendMessage(message);
    }
}
