package org.farmPlugin.bankSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 플레이어가 실제로 자기 잔액을 써서 공격권을 "구매"했을 때만 기록하는 로그.
 * (관리자가 무상으로 발급하는 /돈 공격권, /돈 랜덤공격권, /돈 공격권지급 등은 여기에 남기지 않음)
 *
 * 기록이 남는 지점:
 *  - AttackGuiManager: 지정 공격권을 GUI로 직접 구매할 때
 *  - BankCommand "랜덤공격권지급": 관리자가 요청을 트리거하지만 실제 결제는 받는 사람 본인이 함
 */
public class TicketPurchaseLog {

    public static class PurchaseEntry {
        public final String ticketType;  // "지정" or "랜덤"
        public final long amountPaid;    // 실제로 잔액에서 빠져나간 금액
        public final long finalPower;    // 배수 적용 후 최종 공격권 위력
        public final long timestamp;

        public PurchaseEntry(String ticketType, long amountPaid, long finalPower, long timestamp) {
            this.ticketType = ticketType;
            this.amountPaid = amountPaid;
            this.finalPower = finalPower;
            this.timestamp = timestamp;
        }
    }

    // 구매자 UUID -> 구매 내역 (오래된 순으로 쌓임, 최근 MAX_ENTRIES개까지만 보관)
    private static final Map<UUID, List<PurchaseEntry>> purchasesByBuyer = new ConcurrentHashMap<>();

    // 구매자 UUID -> 누적 총 지출액 (위 리스트가 잘려나가도 총액은 정확하게 유지하기 위해 따로 관리)
    private static final Map<UUID, Long> totalSpentByBuyer = new ConcurrentHashMap<>();

    private static final int MAX_ENTRIES = 10;

    public static void record(UUID buyer, String ticketType, long amountPaid, long finalPower) {
        List<PurchaseEntry> entries = purchasesByBuyer.computeIfAbsent(buyer, k -> Collections.synchronizedList(new ArrayList<>()));

        synchronized (entries) {
            entries.add(new PurchaseEntry(ticketType, amountPaid, finalPower, System.currentTimeMillis()));
            while (entries.size() > MAX_ENTRIES) {
                entries.remove(0);
            }
        }

        totalSpentByBuyer.merge(buyer, amountPaid, Long::sum);
    }

    public static List<PurchaseEntry> getPurchases(UUID buyer) {
        return purchasesByBuyer.getOrDefault(buyer, Collections.emptyList());
    }

    public static long getTotalSpent(UUID buyer) {
        return totalSpentByBuyer.getOrDefault(buyer, 0L);
    }
}