package org.farmPlugin.bankSystem;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AttackTicketListener implements Listener {
    private final BankManager bankManager;
    private final NamespacedKey attackKey;
    private final NamespacedKey targetKey;
    private final NamespacedKey randomKey;
    private final Random random = new Random();

    // 피해자(victim) UUID -> 마지막으로 자신을 공격한 정보
    private static final Map<UUID, AttackLogEntry> lastAttackByVictim = new ConcurrentHashMap<>();

    public static class AttackLogEntry {
        public final String attackerName;
        public final long amount;
        public final boolean wasPositive; // true = 지급됨, false = 차감됨
        public final long timestamp;

        public AttackLogEntry(String attackerName, long amount, boolean wasPositive, long timestamp) {
            this.attackerName = attackerName;
            this.amount = amount;
            this.wasPositive = wasPositive;
            this.timestamp = timestamp;
        }
    }

    // /돈 마지막공격자 [닉네임] 등에서 조회할 때 사용
    public static AttackLogEntry getLastAttacker(UUID victimUuid) {
        return lastAttackByVictim.get(victimUuid);
    }

    public AttackTicketListener(BankManager bankManager) {
        this.bankManager = bankManager;
        this.attackKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_amount");
        this.targetKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_target");
        this.randomKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_random");
    }

    // 공격권은 생성 시점(/돈 공격권, /돈 랜덤공격권)에 대상/모드가 이미 정해져 있으므로
    // 우클릭 즉시 결과가 처리됩니다. (채팅 입력 대기 없음, 모든 유저 사용 가능)
    @EventHandler
    public void onTicketUse(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return; // 오프핸드 중복 발동 방지 (우클릭 1번에 메인/오프 2번 발생)

        Player player = event.getPlayer();
        Action action = event.getAction();

        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType() == Material.AIR || !item.hasItemMeta()) return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.getPersistentDataContainer().has(attackKey, PersistentDataType.LONG)) return;

        event.setCancelled(true);

        Long amountObj = meta.getPersistentDataContainer().get(attackKey, PersistentDataType.LONG);
        if (amountObj == null) return;
        long amount = amountObj;
        boolean isRandom = meta.getPersistentDataContainer().has(randomKey, PersistentDataType.BYTE);
        String targetUuidStr = meta.getPersistentDataContainer().get(targetKey, PersistentDataType.STRING);

        // 공격권 1개 소모
        if (item.getAmount() <= 1) {
            player.getInventory().setItemInMainHand(null);
        } else {
            item.setAmount(item.getAmount() - 1);
        }

        if (isRandom) {
            handleRandomAttack(player, amount);
        } else {
            handleTargetedAttack(player, targetUuidStr, amount);
        }
    }

    private void handleTargetedAttack(Player user, String targetUuidStr, long amount) {
        if (targetUuidStr == null) {
            user.sendMessage("§c공격권 정보가 손상되어 사용할 수 없습니다.");
            return;
        }

        UUID targetUuid;
        try {
            targetUuid = UUID.fromString(targetUuidStr);
        } catch (IllegalArgumentException e) {
            user.sendMessage("§c공격권 정보가 손상되어 사용할 수 없습니다.");
            return;
        }

        OfflinePlayer presetTarget = Bukkit.getOfflinePlayer(targetUuid);

        // 공격한 사람 본인 vs 사전 지정된 대상, 2:8 확률로 실제 영향받을 사람을 결정 (지정 대상이 더 자주 걸림)
        OfflinePlayer affected = random.nextInt(10) < 2 ? user : presetTarget;

        // 사용 시점에도 대상제외/운영자제외 여부를 다시 확인 (발급 이후 새로 제외됐을 수도 있으므로)
        if (isProtectedTarget(affected)) {
            affected = affected.getUniqueId().equals(user.getUniqueId()) ? presetTarget : user;
        }
        if (isProtectedTarget(affected)) {
            user.sendMessage("§c대상이 공격 보호 상태라 공격권이 발동하지 않았습니다. (소모됨)");
            return;
        }

        // 2:8 확률 (20% 지급 / 80% 차감)
        boolean isPositive = random.nextInt(10) < 2;

        long currentMoney = bankManager.getMoney(affected.getUniqueId());
        long newMoney = isPositive ? currentMoney + amount : currentMoney - amount;
        bankManager.setMoney(affected.getUniqueId(), newMoney);

        // 마지막 공격자 기록 + 서버 로그
        lastAttackByVictim.put(affected.getUniqueId(), new AttackLogEntry(user.getName(), amount, isPositive, System.currentTimeMillis()));
        BankSystem.getInstance().getLogger().info("[공격권-지정] " + user.getName() + " -> " + affected.getName()
                + " (" + (isPositive ? "지급" : "차감") + " " + amount + "원, 사전지정대상: " + presetTarget.getName() + ")");

        String affectedName = affected.getName();
        if (isPositive) {
            user.sendMessage("§a[공격권] §e" + affectedName + "§a님에게 §a" + formatMoneyShort(amount) + "원§a이 지급되었습니다!");
            Bukkit.broadcastMessage("§c[공격권] §e" + affectedName + "§c님에게 §a" + formatMoneyShort(amount) + "원§c이 지급되었습니다!");
        } else {
            user.sendMessage("§a[공격권] §e" + affectedName + "§a님의 자산이 §c" + formatMoneyShort(amount) + "원§a만큼 차감되었습니다!");
            Bukkit.broadcastMessage("§c[공격권] §e" + affectedName + "§c님의 자산이 §c" + formatMoneyShort(amount) + "원§c만큼 차감되었습니다!");
        }
    }

    private void handleRandomAttack(Player user, long amount) {
        List<Player> candidates = new ArrayList<>(Bukkit.getOnlinePlayers());
        if (AttackSettings.isExcludeOps()) {
            candidates.removeIf(Player::isOp);
        }
        candidates.removeIf(p -> AttackSettings.isExcludedTarget(p.getUniqueId()));

        if (candidates.isEmpty()) {
            user.sendMessage("§c대상으로 삼을 온라인 플레이어가 없어 공격권이 소모되었습니다.");
            return;
        }

        // 사용한 유저 본인을 포함한 온라인 플레이어 전체 중 무작위 선택
        Player target = candidates.get(random.nextInt(candidates.size()));

        // 2:8 확률 (20% 지급 / 80% 차감)
        boolean isPositive = random.nextInt(10) < 2;

        long currentTargetMoney = bankManager.getMoney(target.getUniqueId());
        long newMoney = isPositive ? currentTargetMoney + amount : currentTargetMoney - amount;
        bankManager.setMoney(target.getUniqueId(), newMoney);

        // 마지막 공격자 기록 + 서버 로그
        lastAttackByVictim.put(target.getUniqueId(), new AttackLogEntry(user.getName(), amount, isPositive, System.currentTimeMillis()));
        BankSystem.getInstance().getLogger().info("[공격권-랜덤] " + user.getName() + " -> " + target.getName()
                + " (" + (isPositive ? "지급" : "차감") + " " + amount + "원)");

        if (isPositive) {
            user.sendMessage("§a[공격 실패] §e" + target.getName() + "§a님에게 §a"
                    + formatMoneyShort(amount) + "원§a이 지급되었습니다!");
            Bukkit.broadcastMessage("§d[공격 실패] §e" + target.getName() + "§d님에게 §a"
                    + formatMoneyShort(amount) + "원§d이 지급되었습니다!");
        } else {
            user.sendMessage("§a[공격 성공] §e" + target.getName() + "§a님의 자산이 §c"
                    + formatMoneyShort(amount) + "원§a만큼 차감되었습니다!");
            Bukkit.broadcastMessage("§d[공격 성공] §e" + target.getName() + "§d님의 자산이 §c"
                    + formatMoneyShort(amount) + "원§d만큼 차감되었습니다!");
        }
    }

    private boolean isProtectedTarget(OfflinePlayer p) {
        if (AttackSettings.isExcludedTarget(p.getUniqueId())) return true;
        return AttackSettings.isExcludeOps() && p.isOp();
    }

    private String formatMoneyShort(long amount) {
        return String.format("%,d", amount);
    }
}