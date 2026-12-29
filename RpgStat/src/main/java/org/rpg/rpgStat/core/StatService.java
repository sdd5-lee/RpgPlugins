package org.rpg.rpgStat.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DamageRequest;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.api.MobProfile;
import org.rpg.rpgStat.api.MobStatProvider;
import org.rpg.rpgStat.api.RpgBuffApplyEvent;
import org.rpg.rpgStat.api.RpgHealEvent;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.RpgStatChangeEvent;
import org.rpg.rpgStat.api.StatAdvisor;
import org.rpg.rpgStat.api.StatModifier;
import org.rpg.rpgStat.api.StatSnapshot;
import org.rpg.rpgStat.buff.ActiveBuff;
import org.rpg.rpgStat.buff.BuffDefinition;
import org.rpg.rpgStat.buff.BuffRegistry;
import org.rpg.rpgStat.player.PlayerData;
import org.rpg.rpgStat.player.PlayerDataStore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** 스탯, 포인트, 효과, 피해 요청을 관리한다. 메인 스레드에서만 쓴다. */
public final class StatService implements RpgStatApi {

    /** 쏜 순간의 스탯과 당긴 정도. 쏜 뒤에 무기를 바꿔도 피해가 바뀌지 않는다. */
    public record Shot(StatSnapshot stats, double force) {
    }

    /** {@link #dealDamage}가 만든 피해를 이벤트에서 알아보기 위한 정보. */
    public static final class PendingDamage {
        public final LivingEntity attacker;
        public final LivingEntity victim;
        public final DamageRequest request;
        private boolean applied;

        private PendingDamage(LivingEntity attacker, LivingEntity victim, DamageRequest request) {
            this.attacker = attacker;
            this.victim = victim;
            this.request = request;
        }

        public void markApplied() {
            applied = true;
        }
    }

    private final JavaPlugin plugin;
    private Settings settings;
    private BuffRegistry buffs;
    private final PlayerDataStore store;
    private final Map<UUID, EntityState> states = new HashMap<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final List<MobStatProvider> providers = new ArrayList<>();
    private final Map<UUID, Shot> shots = new HashMap<>();
    private StatAdvisor advisor;
    private PendingDamage pending;
    private boolean warnedHealthLimit;
    /** 서버가 켜진 뒤로 지난 틱. 짧은 간격을 잴 때만 쓴다. */
    private int clock;

    /** 바닐라 무적 시간과 같은 간격. */
    private static final int ENVIRONMENT_INTERVAL = 10;
    private static final int VANILLA_INVULNERABILITY = 20;

    private final NamespacedKey healthKey;
    private final NamespacedKey attackSpeedKey;
    private final NamespacedKey moveSpeedKey;
    private final NamespacedKey rootKey;

    public StatService(JavaPlugin plugin, Settings settings, BuffRegistry buffs, PlayerDataStore store) {
        this.plugin = plugin;
        this.settings = settings;
        this.buffs = buffs;
        this.store = store;
        healthKey = new NamespacedKey(plugin, "max_health");
        attackSpeedKey = new NamespacedKey(plugin, "attack_speed");
        moveSpeedKey = new NamespacedKey(plugin, "move_speed");
        rootKey = new NamespacedKey(plugin, "root");
    }

    public Settings settings() {
        return settings;
    }

    public BuffRegistry buffRegistry() {
        return buffs;
    }

    @Override
    public Runnable readConfig(ConfigurationSection yaml, Consumer<String> problems) {
        Settings nextSettings = new Settings(yaml, problems);
        BuffRegistry nextBuffs = new BuffRegistry(yaml.getConfigurationSection("buffs"), problems);
        return () -> apply(nextSettings, nextBuffs);
    }

    private void apply(Settings nextSettings, BuffRegistry nextBuffs) {
        settings = nextSettings;
        buffs = nextBuffs;
        store.setRules(settings.levels);
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerData data = players.get(player.getUniqueId());
            if (data != null) fitToRules(player, data);
        }
        for (UUID uuid : List.copyOf(states.keySet())) {
            EntityState state = states.get(uuid);
            if (state == null || !(Bukkit.getEntity(uuid) instanceof LivingEntity entity)) continue;
            state.buffs.values().removeIf(buff -> buffs.get(buff.definition().id()) == null);
            state.buffs.replaceAll((id, buff) -> buff.withDefinition(buffs.get(id)));
            markDirty(entity);
            recalculate(entity, state);
        }
    }

    /** 바뀐 레벨과 포인트 규칙에 맞춘다. 다시 접속할 때와 같은 결과가 나온다. */
    private void fitToRules(Player player, PlayerData data) {
        int level = settings.levels.clamp(data.level());
        if (level != data.level()) data.setLevel(level);
        for (GeneralStat stat : GeneralStat.values()) {
            if (data.points(stat) > settings.levels.statCap()) data.setPoints(stat, settings.levels.statCap());
        }
        resetIfOverspent(player, data);
    }

    // ==========================================
    // 접속과 종료
    // ==========================================

    public void join(Player player, PlayerData data) {
        UUID uuid = player.getUniqueId();
        players.put(uuid, data);
        EntityState state = new EntityState();
        for (PlayerData.SavedBuff saved : data.buffs()) {
            BuffDefinition definition = buffs.find(saved.id());
            if (definition == null || saved.ticks() <= 0 || saved.tier() < 1 || saved.tier() > BuffDefinition.MAX_TIER) continue;
            ActiveBuff buff = new ActiveBuff(definition, saved.tier(), saved.ticks(), saved.source(), saved.sourceAttack(), saved.shield());
            buff.setPotionsUsed(saved.potionsUsed());
            state.buffs.put(definition.id(), buff);
        }
        states.put(uuid, state);
        recalculate(player);
        player.setHealthScale(20);
        if (!player.isDead() && data.healthRatio() > 0) {
            player.setHealth(Math.max(1, data.healthRatio() * maxHealth(player)));
        }
    }

    public void quit(Player player) {
        PlayerData data = players.remove(player.getUniqueId());
        if (data == null) return;
        capture(player, data);
        data.takeDirty();
        store.save(player.getUniqueId(), data);
        states.remove(player.getUniqueId());
        clearAttributes(player);
    }

    /** 바뀐 유저만 저장한다. */
    public void saveDirty() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerData data = players.get(player.getUniqueId());
            if (data == null || !data.takeDirty()) continue;
            saveNow(player, data);
        }
    }

    private void saveNow(Player player, PlayerData data) {
        capture(player, data);
        data.takeDirty();
        store.save(player.getUniqueId(), data);
    }

    private void capture(Player player, PlayerData data) {
        data.setHealthRatio(player.isDead() ? 1 : Math.clamp(player.getHealth() / maxHealth(player), 0, 1));
        List<PlayerData.SavedBuff> saved = new ArrayList<>();
        for (ActiveBuff buff : state(player).buffs.values()) {
            saved.add(new PlayerData.SavedBuff(buff.definition().id(), buff.tier(), buff.remainingTicks(), buff.source(),
                    buff.sourceAttack(), buff.shield(), buff.potionsUsed()));
        }
        data.setBuffs(saved);
    }

    public PlayerData data(Player player) {
        PlayerData data = players.get(player.getUniqueId());
        if (data == null) throw new IllegalStateException("스탯을 아직 불러오지 않은 유저입니다: " + player.getUniqueId());
        return data;
    }

    /** 월드에서 사라진 몬스터의 상태를 지운다. */
    public void forget(LivingEntity entity) {
        EntityState state = states.remove(entity.getUniqueId());
        if (state == null) return;
        setProfile(entity, state, null);
        clearAttributes(entity);
    }

    // ==========================================
    // 스탯
    // ==========================================

    private EntityState state(LivingEntity entity) {
        EntityState state = states.get(entity.getUniqueId());
        if (state == null) {
            state = new EntityState();
            if (!(entity instanceof Player)) setProfile(entity, state, findProfile(entity));
            states.put(entity.getUniqueId(), state);
        }
        if (state.stats == null) recalculate(entity, state);
        return state;
    }

    /** 파티가 동시에 때려도 피해가 사라지지 않도록 RPG 몬스터는 무적 시간을 없앤다. */
    private static void setProfile(LivingEntity entity, EntityState state, MobProfile profile) {
        state.profile = profile;
        if (state.noInvulnerability == (profile != null)) return;
        state.noInvulnerability = profile != null;
        entity.setMaximumNoDamageTicks(state.noInvulnerability ? 0 : VANILLA_INVULNERABILITY);
        if (state.noInvulnerability) entity.setNoDamageTicks(0);
    }

    /** 무적 시간이 없는 몬스터가 용암이나 불에서 매 틱 피해를 받지 않도록, 종류마다 간격을 둔다. 막아야 하면 true. */
    public boolean isEnvironmentHitTooSoon(LivingEntity entity, DamageCause cause) {
        EntityState state = state(entity);
        if (!state.noInvulnerability) return false;
        Integer last = state.environmentHits.get(cause);
        if (last != null && clock - last < ENVIRONMENT_INTERVAL) return true;
        state.environmentHits.put(cause, clock);
        return false;
    }

    /** 창 돌진은 닿아 있는 동안 계속 들어오므로, 같은 대상은 무기 공격 속도의 간격마다 한 번만 맞힌다. 막아야 하면 true. */
    public boolean isChargeHitTooSoon(Player attacker, LivingEntity victim) {
        EntityState state = state(attacker);
        AttributeInstance speed = attacker.getAttribute(Attribute.ATTACK_SPEED);
        int interval = speed == null || speed.getValue() <= 0 ? 20 : (int) Math.ceil(20 / speed.getValue());
        state.chargeHits.values().removeIf(last -> clock - last >= interval);
        return state.chargeHits.putIfAbsent(victim.getUniqueId(), clock) != null;
    }

    private MobProfile findProfile(LivingEntity entity) {
        for (MobStatProvider provider : providers) {
            MobProfile profile = provider.getProfile(entity);
            if (profile != null) return profile;
        }
        return null;
    }

    /** 스탯을 불러온 유저이거나 RPG 몬스터면 true. 나머지 바닐라 몬스터는 자기 피해 수치를 그대로 쓴다. */
    public boolean hasOwnStats(LivingEntity entity) {
        return players.containsKey(entity.getUniqueId()) || state(entity).profile != null;
    }

    /** 스탯이나 효과가 하나라도 있으면 true. */
    public boolean isManaged(LivingEntity entity) {
        if (hasOwnStats(entity)) return true;
        EntityState state = state(entity);
        return !state.buffs.isEmpty() || !state.sources.isEmpty();
    }

    @Override
    public StatSnapshot getStats(LivingEntity entity) {
        return state(entity).stats;
    }

    /** 지금 스탯에 변화를 더해서 계산만 해 본다. */
    public StatSnapshot statsWith(LivingEntity entity, Collection<StatModifier> extra) {
        EntityState state = state(entity);
        List<StatModifier> modifiers = state.modifiers();
        modifiers.addAll(extra);
        return calculate(entity, state, modifiers);
    }

    private StatSnapshot calculate(LivingEntity entity, EntityState state, List<StatModifier> modifiers) {
        return calculate(entity, state, modifiers, Map.of());
    }

    /** 스탯이 없는 몬스터의 공격력. 바닐라 피해를 기본값으로 넣어 무력 같은 디버프가 적용되게 한다. */
    public double attackFrom(LivingEntity entity, double base) {
        EntityState state = state(entity);
        return calculate(entity, state, state.modifiers(), Map.of(DetailStat.ATTACK, base)).get(DetailStat.ATTACK);
    }

    private StatSnapshot calculate(LivingEntity entity, EntityState state, List<StatModifier> modifiers, Map<DetailStat, Double> override) {
        PlayerData data = players.get(entity.getUniqueId()); // NPC처럼 접속하지 않은 유저 엔티티는 없다
        if (data != null) {
            return settings.calculator.calculate(data.level(), settings.playerBase(data.level()), data.points(), modifiers, true);
        }
        Map<DetailStat, Double> base = new EnumMap<>(DetailStat.class);
        base.put(DetailStat.CRIT_DAMAGE, 150.0);
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        base.put(DetailStat.MAX_HEALTH, health == null ? 20.0 : health.getBaseValue());
        if (state.profile != null) base.putAll(state.profile.stats());
        base.putAll(override);
        int level = state.profile == null ? 1 : state.profile.level();
        return settings.calculator.calculate(level, base, Map.of(), modifiers, false);
    }

    public void recalculate(LivingEntity entity) {
        EntityState state = states.get(entity.getUniqueId());
        if (state == null) state(entity);
        else recalculate(entity, state);
    }

    private void recalculate(LivingEntity entity, EntityState state) {
        state.stats = calculate(entity, state, state.modifiers());
        applyAttributes(entity, state);
        Bukkit.getPluginManager().callEvent(new RpgStatChangeEvent(entity, state.stats));
    }

    @Override
    public void setSource(LivingEntity entity, String source, Collection<StatModifier> modifiers) {
        EntityState state = state(entity);
        List<StatModifier> next = List.copyOf(modifiers);
        List<StatModifier> previous = next.isEmpty() ? state.sources.remove(source) : state.sources.put(source, next);
        if (next.equals(previous == null ? List.of() : previous)) return;
        recalculate(entity, state);
    }

    @Override
    public void removeSource(LivingEntity entity, String source) {
        setSource(entity, source, List.of());
    }

    @Override
    public Map<DetailStat, Double> getPerPoint(GeneralStat stat) {
        return settings.calculator.perPoint(stat);
    }

    @Override
    public void setAdvisor(StatAdvisor advisor) {
        this.advisor = advisor;
    }

    /** 추천할 쪽이 없으면 null. */
    public StatAdvisor advisor() {
        return advisor;
    }

    @Override
    public void registerMobProvider(MobStatProvider provider) {
        providers.add(provider);
        reloadProfiles();
    }

    @Override
    public void unregisterMobProvider(MobStatProvider provider) {
        if (providers.remove(provider)) reloadProfiles();
    }

    private void reloadProfiles() {
        for (UUID uuid : List.copyOf(states.keySet())) {
            if (Bukkit.getEntity(uuid) instanceof LivingEntity entity) refreshMob(entity);
        }
    }

    @Override
    public void refreshMob(LivingEntity entity) {
        if (entity instanceof Player) return;
        EntityState state = state(entity);
        setProfile(entity, state, findProfile(entity));
        recalculate(entity, state);
    }

    // ==========================================
    // 바닐라 속성에 반영
    // ==========================================

    public double maxHealth(LivingEntity entity) {
        AttributeInstance attribute = entity.getAttribute(Attribute.MAX_HEALTH);
        return attribute == null ? 20 : Math.max(1, attribute.getValue());
    }

    private void applyAttributes(LivingEntity entity, EntityState state) {
        StatSnapshot stats = state.stats;
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            double before = maxHealth(entity);
            double ratio = entity.getHealth() / before;
            double wanted = stats.get(DetailStat.MAX_HEALTH);
            setModifier(health, healthKey, wanted - health.getBaseValue(), AttributeModifier.Operation.ADD_NUMBER);
            double after = maxHealth(entity);
            // 최대 체력이 바뀌어도 남은 체력의 비율은 그대로 둔다
            if (after != before && !entity.isDead() && entity.getHealth() > 0) {
                entity.setHealth(Math.clamp(ratio * after, Math.min(1, after), after));
            }
            if (!warnedHealthLimit && after < wanted - 1) {
                warnedHealthLimit = true;
                plugin.getLogger().warning("최대 체력이 서버 한도에 걸렸습니다(" + Math.round(wanted) + " → " + Math.round(after)
                        + "). spigot.yml의 settings.attribute.maxHealth.max를 올려 주세요.");
            }
        }
        setModifier(entity.getAttribute(Attribute.ATTACK_SPEED), attackSpeedKey,
                stats.get(DetailStat.ATTACK_SPEED) / 100, AttributeModifier.Operation.ADD_SCALAR);
        setModifier(entity.getAttribute(Attribute.MOVEMENT_SPEED), moveSpeedKey,
                stats.get(DetailStat.MOVE_SPEED) / 100, AttributeModifier.Operation.ADD_SCALAR);
        double root = state.isRestricted(BuffDefinition.Restriction.MOVE) ? -1 : 0;
        setModifier(entity.getAttribute(Attribute.MOVEMENT_SPEED), rootKey, root, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        setModifier(entity.getAttribute(Attribute.JUMP_STRENGTH), rootKey, root, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
    }

    /** 속성은 월드 파일에도 저장되므로, 플러그인을 빼거나 청크가 내려갈 때 남지 않게 지운다. */
    public void clearAttributes(LivingEntity entity) {
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            double ratio = entity.getHealth() / maxHealth(entity);
            double before = maxHealth(entity);
            setModifier(health, healthKey, 0, AttributeModifier.Operation.ADD_NUMBER);
            double after = maxHealth(entity);
            if (after != before && !entity.isDead() && entity.getHealth() > 0) entity.setHealth(Math.clamp(ratio * after, Math.min(1, after), after));
        }
        setModifier(entity.getAttribute(Attribute.ATTACK_SPEED), attackSpeedKey, 0, AttributeModifier.Operation.ADD_SCALAR);
        setModifier(entity.getAttribute(Attribute.MOVEMENT_SPEED), moveSpeedKey, 0, AttributeModifier.Operation.ADD_SCALAR);
        setModifier(entity.getAttribute(Attribute.MOVEMENT_SPEED), rootKey, 0, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        setModifier(entity.getAttribute(Attribute.JUMP_STRENGTH), rootKey, 0, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
    }

    public void clearAllAttributes() {
        for (UUID uuid : List.copyOf(states.keySet())) {
            if (Bukkit.getEntity(uuid) instanceof LivingEntity entity) forget(entity);
        }
    }

    private static void setModifier(AttributeInstance attribute, NamespacedKey key, double amount,
                                    AttributeModifier.Operation operation) {
        if (attribute == null) return;
        for (AttributeModifier modifier : List.copyOf(attribute.getModifiers())) {
            if (!modifier.getKey().equals(key)) continue;
            if (modifier.getAmount() == amount) return;
            attribute.removeModifier(modifier);
        }
        if (amount != 0) attribute.addModifier(new AttributeModifier(key, amount, operation, EquipmentSlotGroup.ANY));
    }

    // ==========================================
    // 레벨과 포인트
    // ==========================================

    @Override
    public int getLevel(Player player) {
        return data(player).level();
    }

    @Override
    public void setLevel(Player player, int level) {
        if (level < 1 || level > settings.levels.maxLevel()) {
            throw new IllegalArgumentException("레벨은 1부터 " + settings.levels.maxLevel() + "까지입니다: " + level);
        }
        changeLevel(player, level);
    }

    @Override
    public boolean ascend(Player player) {
        if (data(player).level() != settings.levels.maxLevel()) return false;
        changeLevel(player, settings.levels.ascendedLevel());
        return true;
    }

    private void changeLevel(Player player, int level) {
        PlayerData data = data(player);
        data.setLevel(level);
        resetIfOverspent(player, data);
        recalculate(player);
    }

    /** 레벨이나 추가 포인트가 줄어 찍은 포인트가 더 많아지면 모두 되돌린다. */
    private void resetIfOverspent(Player player, PlayerData data) {
        if (data.availablePoints(settings.levels) >= 0) return;
        data.clearPoints();
        player.sendMessage("§e[스탯] §f받은 포인트가 줄어서 찍은 스탯을 모두 되돌렸습니다.");
    }

    @Override
    public int getPoints(Player player, GeneralStat stat) {
        return data(player).points(stat);
    }

    @Override
    public int getAvailablePoints(Player player) {
        return data(player).availablePoints(settings.levels);
    }

    @Override
    public boolean addPoints(Player player, GeneralStat stat, int amount) {
        PlayerData data = data(player);
        if (amount <= 0 || amount > data.availablePoints(settings.levels)) return false;
        if (amount > settings.levels.statCap() - data.points(stat)) return false;
        data.setPoints(stat, data.points(stat) + amount);
        recalculate(player);
        return true;
    }

    @Override
    public int refundPoints(Player player, GeneralStat stat, int amount) {
        PlayerData data = data(player);
        int refunded = Math.min(Math.max(0, amount), data.points(stat));
        if (refunded == 0) return 0;
        data.setPoints(stat, data.points(stat) - refunded);
        recalculate(player);
        return refunded;
    }

    @Override
    public int resetPoints(Player player) {
        int refunded = data(player).clearPoints();
        if (refunded > 0) recalculate(player);
        return refunded;
    }

    /** 레벨과 상관없이 관리자가 주거나 빼는 포인트. */
    public void addBonusPoints(Player player, int amount) {
        PlayerData data = data(player);
        data.setBonusPoints(Math.addExact(data.bonusPoints(), amount));
        resetIfOverspent(player, data);
        recalculate(player);
    }

    @Override
    public int getStatCap() {
        return settings.levels.statCap();
    }

    @Override
    public boolean hasGrant(Player player, String source) {
        return data(player).grants().containsKey(source);
    }

    @Override
    public boolean grantPoints(Player player, String source, int amount) {
        if (source == null || source.isBlank()) throw new IllegalArgumentException("포인트를 받은 출처가 필요합니다.");
        if (amount <= 0) throw new IllegalArgumentException("포인트는 1 이상이어야 합니다: " + amount);
        PlayerData data = data(player);
        if (data.grants().containsKey(source)) return false;
        data.addGrant(source, amount);
        saveNow(player, data);
        player.sendMessage("§a[스탯] §f스탯 포인트 " + amount + "을(를) 받았습니다. (남은 포인트 " + getAvailablePoints(player) + ")");
        return true;
    }

    // ==========================================
    // 효과
    // ==========================================

    @Override
    public Map<String, String> getBuffNames() {
        Map<String, String> result = new LinkedHashMap<>();
        for (BuffDefinition definition : buffs.all()) result.put(definition.id(), definition.name());
        return result;
    }

    @Override
    public boolean applyBuff(LivingEntity target, String buffId, int tier, int ticks, LivingEntity source) {
        BuffDefinition definition = buffs.find(buffId);
        if (definition == null) throw new IllegalArgumentException("없는 효과입니다: " + buffId);
        if (tier < 1 || tier > BuffDefinition.MAX_TIER) throw new IllegalArgumentException("단계는 1부터 3까지입니다: " + tier);
        if (target.isDead()) return false;
        if (definition.playersOnly() && !(target instanceof Player)) return false;
        if (definition.harmful() && isPvpBlocked(source, target)) return false;

        EntityState state = state(target);
        boolean control = definition.tags().contains(BuffDefinition.TAG_CONTROL);
        if (isImmune(state.profile, definition) || control && state.controlImmuneTicks > 0) return false;
        ActiveBuff current = state.buffs.get(definition.id());
        if (current != null && current.tier() > tier) return false;
        // 풀리기 전에 다시 걸어 계속 묶어 두는 것을 막는다
        if (control && current != null) return false;

        double duration = ticks > 0 ? ticks : definition.defaultTicks(tier);
        if (definition.harmful() && !definition.persistent()) duration *= 1 - state.stats.get(DetailStat.STATUS_RESIST) / 100;

        RpgBuffApplyEvent event = new RpgBuffApplyEvent(target, source, definition.id(), tier, (int) Math.max(1, Math.round(duration)));
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || event.getTicks() <= 0) return false;

        // 건 대상이 없으면(명령어블럭 등) 받는 대상의 공격력으로 지속 피해를 계산한다
        StatSnapshot caster = getStats(source != null ? source : target);
        double attack = caster.get(DamageKind.higher(caster).attack());
        double shield = maxHealth(target) * BuffDefinition.at(definition.shield(), tier) / 100;
        ActiveBuff applied = new ActiveBuff(definition, tier, event.getTicks(), source == null ? null : source.getUniqueId(), attack, shield);
        state.buffs.put(definition.id(), current != null && current.tier() == tier ? current.renewed(applied) : applied);
        markDirty(target);
        recalculate(target, state);
        if (!canTravel(target)) target.setGliding(false);
        if (definition.persistent() && current == null) {
            target.sendMessage("§4[보스전] §f" + definition.name() + ": " + definition.bossRules().description());
        }
        return true;
    }

    /** 유저끼리 싸울 수 없는 설정에서 다른 유저를 공격하는 것이면 true. */
    public boolean isPvpBlocked(LivingEntity attacker, LivingEntity victim) {
        return !settings.pvpEnabled && attacker instanceof Player && victim instanceof Player && !attacker.equals(victim);
    }

    private static boolean isImmune(MobProfile profile, BuffDefinition definition) {
        return profile != null && (profile.immunities().contains(definition.id())
                || !Collections.disjoint(profile.immunities(), definition.tags()));
    }

    private void markDirty(LivingEntity entity) {
        PlayerData data = players.get(entity.getUniqueId());
        if (data != null) data.setBuffs(data.buffs());
    }

    @Override
    public boolean removeBuff(LivingEntity target, String buffId) {
        BuffDefinition definition = buffs.find(buffId);
        if (definition == null) return false;
        EntityState state = state(target);
        if (state.buffs.remove(definition.id()) == null) return false;
        if (definition.persistent()) target.sendMessage("§a[보스전] §f" + definition.name() + "이(가) 풀렸습니다.");
        markDirty(target);
        recalculate(target, state);
        return true;
    }

    /** 보스전 디버프는 {@code includePersistent}가 true일 때만 지운다. */
    public void clearBuffs(LivingEntity target, boolean includePersistent) {
        EntityState state = states.get(target.getUniqueId());
        if (state == null || state.buffs.isEmpty()) return;
        state.buffs.values().removeIf(buff -> includePersistent || !buff.definition().persistent());
        state.controlImmuneTicks = 0;
        markDirty(target);
        recalculate(target, state);
    }

    @Override
    public List<BuffView> getBuffs(LivingEntity target) {
        return state(target).buffs.values().stream().map(ActiveBuff::view).toList();
    }

    @Override
    public double getShield(LivingEntity target) {
        return shield(target);
    }

    @Override
    public boolean canUseSkill(LivingEntity entity) {
        return !state(entity).isRestricted(BuffDefinition.Restriction.SKILL);
    }

    @Override
    public boolean canUseSkill(LivingEntity entity, String skillId) {
        if (!canUseSkill(entity)) return false;
        for (ActiveBuff buff : state(entity).buffs.values()) {
            if (buff.definition().bossRules().blockedSkills().contains(skillId)) return false;
        }
        return true;
    }

    @Override
    public boolean canTravel(LivingEntity entity) {
        EntityState state = states.get(entity.getUniqueId());
        return state == null || !state.isRestricted(BuffDefinition.Restriction.TRAVEL);
    }

    @Override
    public void setSafeArea(Player player, BoundingBox area) {
        state(player).safeArea = area == null ? null : area.clone();
    }

    /** 물약을 더 쓸 수 없으면 그 효과, 쓸 수 있으면 null. */
    public BuffView potionBlock(Player player) {
        for (ActiveBuff buff : state(player).buffs.values()) {
            int limit = buff.definition().potionLimit(buff.tier());
            if (limit >= 0 && buff.potionsUsed() >= limit) return buff.view();
        }
        return null;
    }

    public void countPotion(Player player) {
        for (ActiveBuff buff : state(player).buffs.values()) {
            if (buff.definition().potionLimit(buff.tier()) < 0) continue;
            buff.setPotionsUsed(buff.potionsUsed() + 1);
            markDirty(player);
        }
    }

    /** 1초마다 시야 제한과 구역 밖 피해를 적용한다. */
    public void tickBossRules(Player player) {
        EntityState state = states.get(player.getUniqueId());
        if (state == null || state.buffs.isEmpty() || player.isDead()) return;
        double percent = 0;
        boolean darkness = false;
        for (ActiveBuff buff : state.buffs.values()) {
            BuffDefinition.BossRules rules = buff.definition().bossRules();
            darkness |= rules.darkness();
            percent += BuffDefinition.at(rules.outsideDamage(), buff.tier());
        }
        // 우유로 지워도 다시 걸리고, 디버프가 풀리면 저절로 사라진다
        if (darkness) player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, false, false));
        if (percent > 0 && state.safeArea != null && !state.safeArea.contains(player.getLocation().toVector())) {
            strike(null, player, DamageRequest.fixed(maxHealth(player) * percent / 100));
        }
    }

    @Override
    public boolean canAttack(LivingEntity entity) {
        EntityState state = states.get(entity.getUniqueId());
        return state == null || !state.isRestricted(BuffDefinition.Restriction.ATTACK);
    }

    /** 효과의 시간을 흘려보내고 주기 효과를 발동한다. */
    public void tickBuffs(int ticks) {
        clock += ticks;
        for (UUID uuid : List.copyOf(states.keySet())) {
            EntityState state = states.get(uuid);
            if (state == null || state.buffs.isEmpty() && state.controlImmuneTicks <= 0) continue;
            if (!(Bukkit.getEntity(uuid) instanceof LivingEntity entity) || entity.isDead()) continue;
            tickBuffs(entity, state, ticks);
        }
    }

    private void tickBuffs(LivingEntity entity, EntityState state, int ticks) {
        state.controlImmuneTicks = Math.max(0, state.controlImmuneTicks - ticks);
        Location now = entity.getLocation();
        state.moving = state.lastLocation != null && state.lastLocation.getWorld() == now.getWorld()
                && state.lastLocation.distanceSquared(now) > 0.0025;
        state.lastLocation = now;

        List<ActiveBuff> due = new ArrayList<>();
        boolean expired = false;
        for (Iterator<ActiveBuff> it = state.buffs.values().iterator(); it.hasNext(); ) {
            ActiveBuff buff = it.next();
            if (buff.advance(ticks)) due.add(buff);
            if (buff.remainingTicks() > 0 && !buff.isShieldBroken()) continue;
            it.remove();
            expired = true;
            if (buff.definition().tags().contains(BuffDefinition.TAG_CONTROL)) {
                state.controlImmuneTicks = settings.controlImmunityTicks;
            }
        }
        if (expired) {
            markDirty(entity);
            recalculate(entity, state);
        }
        // 피해로 대상이 죽거나 효과가 바뀔 수 있으므로 순회가 끝난 뒤에 발동한다
        for (ActiveBuff buff : due) {
            if (entity.isDead()) return;
            firePeriodic(entity, state, buff);
        }
    }

    /** 효과를 건 대상. 접속을 끊었거나 사라졌으면 null. */
    private static LivingEntity sourceOf(ActiveBuff buff) {
        return buff.source() != null && Bukkit.getEntity(buff.source()) instanceof LivingEntity living ? living : null;
    }

    private void firePeriodic(LivingEntity entity, EntityState state, ActiveBuff buff) {
        BuffDefinition.Periodic periodic = buff.definition().periodic();
        LivingEntity source = sourceOf(buff);
        double heal = BuffDefinition.at(periodic.heal(), buff.tier());
        if (heal > 0) heal(source, entity, maxHealth(entity) * heal / 100);
        double damage = BuffDefinition.at(periodic.damage(), buff.tier());
        if (damage <= 0) return;
        double attack = buff.sourceAttack() * damage / 100 * (state.moving ? periodic.movingMultiplier() : 1);
        strike(source, entity, DamageRequest.overTime(periodic.kind(), attack));
    }

    // ==========================================
    // 피해와 회복
    // ==========================================

    @Override
    public boolean dealDamage(LivingEntity attacker, LivingEntity target, DamageRequest request) {
        return strike(attacker, target, request);
    }

    @Override
    public double estimateDamage(LivingEntity attacker, DamageRequest request, boolean critical) {
        StatSnapshot stats = getStats(attacker);
        double damage = requestedAttack(attacker, stats, request.kindFor(stats), request) * damageMultiplier(attacker, BuffDefinition::damageDealt);
        if (critical) damage *= stats.get(DetailStat.CRIT_DAMAGE) / 100;
        return Math.max(settings.minimumDamage, damage);
    }

    /** 요청한 피해의 계수까지 곱한 공격력. */
    public double requestedAttack(LivingEntity attacker, StatSnapshot stats, DamageKind kind, DamageRequest request) {
        return (request.fixedAttack() >= 0 ? request.fixedAttack() : baseAttack(attacker, stats, kind)) * request.coefficient();
    }

    /** 힘과 나약함 포션은 공격력만 바꾼다. */
    public double baseAttack(LivingEntity attacker, StatSnapshot stats, DamageKind kind) {
        return stats.get(kind.attack()) * (kind == DamageKind.PHYSICAL ? potionMultiplier(attacker) : 1);
    }

    /** 바닐라 피해를 1만큼 일으키고, 이벤트에서 실제 수치로 바꾼다. */
    private boolean strike(LivingEntity attacker, LivingEntity target, DamageRequest request) {
        if (target.isDead()) return false;
        DamageSource.Builder source = DamageSource.builder(DamageType.MAGIC);
        if (attacker != null) source.withCausingEntity(attacker).withDirectEntity(attacker);

        PendingDamage previous = pending;
        PendingDamage current = new PendingDamage(attacker, target, request);
        int noDamageTicks = target.getNoDamageTicks();
        double lastDamage = target.getLastDamage();
        target.setNoDamageTicks(0);
        pending = current;
        try {
            target.damage(1, source.build());
        } finally {
            pending = previous;
            // 지속 피해가 무적 시간을 만들어 일반 공격을 막지 않게 되돌린다
            target.setNoDamageTicks(noDamageTicks);
            target.setLastDamage(lastDamage);
        }
        return current.applied;
    }

    /** 지금 처리 중인 피해가 {@link #dealDamage}로 요청된 것이면 그 정보, 아니면 null. */
    public PendingDamage pendingFor(LivingEntity victim) {
        return pending != null && pending.victim.equals(victim) ? pending : null;
    }

    /** 몬스터의 기본 공격이 물리인지 마법인지. */
    public DamageKind attackKind(LivingEntity mob) {
        MobProfile profile = state(mob).profile;
        return profile == null ? DamageKind.PHYSICAL : profile.attackKind();
    }

    public Shot shot(Projectile projectile) {
        return shots.get(projectile.getUniqueId());
    }

    public void trackShot(Entity projectile, StatSnapshot stats, double force) {
        shots.put(projectile.getUniqueId(), new Shot(stats, force));
    }

    public void forgetShot(Entity projectile) {
        shots.remove(projectile.getUniqueId());
    }

    @Override
    public double getShotAttack(Projectile projectile) {
        Shot shot = shot(projectile);
        if (shot == null || !(projectile.getShooter() instanceof LivingEntity shooter)) return 0;
        return shot.stats().get(DetailStat.ATTACK) * potionMultiplier(shooter) * shot.force();
    }

    public double potionMultiplier(LivingEntity attacker) {
        if (attacker == null) return 1;
        double percent = effectLevel(attacker, PotionEffectType.STRENGTH) * settings.strengthPotionPercent
                - effectLevel(attacker, PotionEffectType.WEAKNESS) * settings.weaknessPotionPercent;
        return Math.max(0, 1 + percent / 100);
    }

    public static int effectLevel(LivingEntity entity, PotionEffectType type) {
        PotionEffect effect = entity.getPotionEffect(type);
        return effect == null ? 0 : effect.getAmplifier() + 1;
    }

    @Override
    public double heal(LivingEntity target, double amount) {
        if (target.isDead() || amount <= 0) return 0;
        double before = target.getHealth();
        double after = Math.min(maxHealth(target), before + amount * healingMultiplier(target));
        if (after <= before) return 0;
        target.setHealth(after);
        return after - before;
    }

    @Override
    public double heal(LivingEntity healer, LivingEntity target, double amount) {
        double healed = heal(target, amount);
        if (healed > 0 && healer != null) Bukkit.getPluginManager().callEvent(new RpgHealEvent(healer, target, healed, false));
        return healed;
    }

    /** 물약과 음식의 회복량 배율. */
    public double consumableMultiplier(LivingEntity target) {
        return Math.max(0, 1 + state(target).sum(definition -> definition.bossRules().consumableHealing()) / 100);
    }

    public double healingMultiplier(LivingEntity target) {
        return Math.max(0, 1 + state(target).sum(BuffDefinition::healingReceived) / 100);
    }

    /** 주는 피해나 받는 피해 버프의 배율. 합계를 설정한 한도 안으로 맞춘다. */
    public double damageMultiplier(LivingEntity entity, Function<BuffDefinition, double[]> values) {
        return 1 + Math.clamp(state(entity).sum(values), -settings.buffLimit, settings.buffLimit) / 100;
    }

    public double reflectPercent(LivingEntity entity) {
        return state(entity).sum(BuffDefinition::reflect);
    }

    public double shield(LivingEntity entity) {
        return state(entity).shield();
    }

    /** 먼저 걸린 보호막부터 깎는다. 다 닳은 보호막은 다음 시간 처리 때 사라진다. */
    public void consumeShield(LivingEntity entity, double amount) {
        for (ActiveBuff buff : List.copyOf(state(entity).buffs.values())) {
            double used = Math.min(amount, buff.shield());
            if (used <= 0) continue;
            buff.consumeShield(used);
            amount -= used;
            LivingEntity source = sourceOf(buff);
            if (source != null) Bukkit.getPluginManager().callEvent(new RpgHealEvent(source, entity, used, true));
        }
    }

    public double lastDamage(LivingEntity entity) {
        return state(entity).lastDamage;
    }

    public void setLastDamage(LivingEntity entity, double damage) {
        state(entity).lastDamage = damage;
    }

    /** 1초마다 체력 재생 스탯만큼 회복한다. */
    public void regenerate() {
        for (Map.Entry<UUID, EntityState> entry : List.copyOf(states.entrySet())) {
            StatSnapshot stats = entry.getValue().stats;
            if (stats == null || stats.get(DetailStat.HEALTH_REGEN) <= 0) continue;
            if (Bukkit.getEntity(entry.getKey()) instanceof LivingEntity entity) heal(entity, stats.get(DetailStat.HEALTH_REGEN));
        }
    }
}
