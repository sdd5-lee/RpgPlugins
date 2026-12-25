package org.Economy.economyShop.shop;

public class ShopItemData {

    // 9999 이상이면 "무한"으로 취급하는 기존 컨벤션을 명시적인 상수로 표현
    public static final long INFINITE = 9999;

    private final String itemName;
    private final String base64;
    /** "rpgitem:이름"처럼 이름표로 구분하는 상품이면 그 이름, 아니면 null. */
    private final String itemId;
    private long buyPrice;
    private long sellPrice;
    private long stock;
    private long salesLimit;

    // 🔗 연동 아이템: 이 상품이 buy/sell 될 때 함께 소모될 다른 상품(같은 상점 내 itemName)
    private String linkedItemName; // null이면 연동 없음
    private long linkedAmount;     // 이 상품 1개당 연동 상품이 소모되는 수량

    // 🪣 공유 매입한도 풀: 여러 아이템이 하나의 "매입 가능 총량"을 서로 다른 단위로 나눠 쓰는 경우
    // (예: 다이아몬드 1개, 다이아몬드블럭 9개 - 팔 때마다 이 풀이 줄어들고 매입한도는 풀÷단위로 계산됨)
    private String poolId;              // null이면 미사용 (일반 독립 매입한도)
    private long poolUnitsPerItem = 1;  // 이 상품 1개를 팔 때 소모되는 풀 단위 수

    public ShopItemData(String itemName, String base64, String itemId, long buyPrice, long sellPrice, long stock, long salesLimit) {
        this.itemName = itemName;
        this.base64 = base64;
        this.itemId = itemId;
        this.buyPrice = buyPrice;
        this.sellPrice = sellPrice;
        this.stock = stock;
        this.salesLimit = salesLimit;
    }
    public String getItemName() { return itemName; }
    public String getBase64() { return base64; }
    public String getItemId() { return itemId; }
    public long getBuyPrice() { return buyPrice; }
    public long getSellPrice() { return sellPrice; }
    public long getStock() { return stock; }
    public long getSalesLimit() {
        return salesLimit;
    }

    public String getLinkedItemName() { return linkedItemName; }
    public long getLinkedAmount() { return linkedAmount; }
    public boolean hasLink() { return linkedItemName != null && linkedAmount > 0; }

    public void setLinkConfig(String linkedItemName, long linkedAmount) {
        this.linkedItemName = linkedItemName;
        this.linkedAmount = linkedAmount;
    }

    public String getPoolId() { return poolId; }
    public long getPoolUnitsPerItem() { return poolUnitsPerItem; }
    public boolean hasPool() { return poolId != null; }

    public void setPoolConfig(String poolId, long poolUnitsPerItem) {
        this.poolId = poolId;
        this.poolUnitsPerItem = poolUnitsPerItem <= 0 ? 1 : poolUnitsPerItem;
    }

    // 🪣 공유 재고 풀 값이 바뀔 때 ShopManager가 표시용 매입한도를 계산해서 덮어씀
    public void setPooledSalesLimit(long salesLimit) {
        this.salesLimit = salesLimit;
    }

    // 🪣 풀 기반 상품이 판매(매입)될 때, 매입한도는 풀이 관리하므로 재고만 독립적으로 증가시킴
    public void restockOnly(long amount) {
        if (this.stock < 9999) {
            this.stock += amount;
        }
    }

    public boolean isInfiniteStock() {
        return stock >= INFINITE;
    }

    public boolean isInfiniteSalesLimit() {
        return salesLimit >= INFINITE;
    }

    public void buyItem(long amount) {
        if (this.stock < 9999) {
            this.stock -= amount;
            if (this.stock < 0) this.stock = 0;
        }
    }
    public void sellItem(long amount) {
        if (this.salesLimit < 9999) {
            this.salesLimit -= amount;
            if (this.salesLimit < 0) this.salesLimit = 0;
        }

        if (this.stock < 9999) {
            this.stock += amount;
        }
    }

    public void setBuyConfig(long buyPrice,long stock) {
        this.buyPrice = buyPrice;
        this.stock = stock;
    }
    public void setSellConfig(long sellPrice,long salesLimit) {
        this.sellPrice = sellPrice;
        this.salesLimit = salesLimit;
    }
}