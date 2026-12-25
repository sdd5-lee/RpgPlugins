package org.Economy.utilityCore.nbtenchant.manager;

/** 게임 안에서 바꿀 수 있는 인챈트 수치. config.yml의 enchants에 적고, 적지 않으면 기본값을 쓴다. */
public enum EnchantValue {
    DESTRUCTIVE_POWER("destructive-power", "파괴의힘", "레벨마다 공격력(%)", 3, 0.5, 1000),
    ADV_SHARPNESS("adv-sharpness", "상위날카로움", "레벨마다 공격력(%)", 2, 0.5, 1000),
    LIFESTEAL("lifesteal", "흡혈", "레벨마다 회복(%)", 1, 0.5, 100),
    FRENZY("frenzy", "광란", "레벨마다 공격 속도(%)", 5, 0.5, 1000),
    EXECUTE_HEALTH("execute-health", "처형", "대상의 남은 체력(%)", 15, 1, 100),
    EXECUTE_DAMAGE("execute-damage", "처형", "늘어나는 피해(%)", 20, 1, 1000),
    RESONANCE_BASE("resonance-base", "공명", "기본 피해(%)", 5, 1, 1000),
    RESONANCE("resonance", "공명", "레벨마다 피해(%)", 5, 1, 1000),
    RESONANCE_RADIUS("resonance-radius", "공명", "반경(칸)", 5, 0.5, 32),
    GREED_STRIKE("greed-strike", "탐욕의일격", "레벨마다 확률(%)", 20, 1, 100),
    GUILLOTINE_BASE("guillotine-base", "단두대", "기본 확률(%)", 5, 1, 100),
    GUILLOTINE("guillotine", "단두대", "레벨마다 확률(%)", 5, 1, 100),

    ADV_POWER("adv-power", "상위힘", "레벨마다 화살 피해(%)", 2, 0.5, 1000),
    EXPLOSIVE_ARROW_BASE("explosive-arrow-base", "폭발화살", "기본 피해(%)", 10, 1, 1000),
    EXPLOSIVE_ARROW("explosive-arrow", "폭발화살", "레벨마다 피해(%)", 10, 1, 1000),
    EXPLOSIVE_ARROW_RADIUS("explosive-arrow-radius", "폭발화살", "반경(칸)", 4, 0.5, 32),

    GIANT_VITALITY("giant-vitality", "거인의생명력", "부위와 레벨마다 체력(%)", 1, 0.5, 1000),
    IRON_ARMOR("iron-armor", "철갑", "부위와 레벨마다 방어력(%)", 1, 0.5, 1000),
    ADV_PROTECTION("adv-protection", "상위보호", "부위와 레벨마다 방어력(%)", 2, 0.5, 1000),
    WIND_STEP("wind-step", "바람의걸음", "부위와 레벨마다 이동 속도(%)", 2, 0.5, 1000),
    MAGNET("magnet", "자석", "레벨마다 반경(칸)", 5, 0.5, 32),

    ORE_BLESSING("ore-blessing", "광맥의축복", "레벨마다 확률(%)", 15, 1, 100),
    GOD_ORE_BLESSING("god-ore-blessing", "신의축복[광맥]", "레벨마다 확률(%)", 15, 1, 100),
    TIMBER_BLESSING("timber-blessing", "벌목의축복", "레벨마다 확률(%)", 15, 1, 100),
    GOD_TIMBER_BLESSING("god-timber-blessing", "신의축복[벌목]", "레벨마다 확률(%)", 15, 1, 100),
    HASTE_HANDS("haste-hands", "성급한손놀림", "레벨마다 확률(%)", 10, 1, 100),
    CROP_TO_BONE_BASE("crop-to-bone-base", "작물=뼈", "기본 확률(%)", 10, 1, 100),
    CROP_TO_BONE("crop-to-bone", "작물=뼈", "레벨마다 확률(%)", 10, 1, 100),
    SHEEP_BLESSING("sheep-blessing", "양의축복", "레벨마다 확률(%)", 16, 1, 100);

    private final String path;
    private final String enchant;
    private final String label;
    private final double fallback;
    private final double step;
    private final double max;

    EnchantValue(String path, String enchant, String label, double fallback, double step, double max) {
        this.path = "enchants." + path;
        this.enchant = enchant;
        this.label = label;
        this.fallback = fallback;
        this.step = step;
        this.max = max;
    }

    public String path() {
        return path;
    }

    /** 이 수치를 쓰는 인챈트의 이름. */
    public String enchant() {
        return enchant;
    }

    public String label() {
        return label;
    }

    public double fallback() {
        return fallback;
    }

    /** 창에서 한 번 누를 때 바뀌는 크기. */
    public double step() {
        return step;
    }

    public double max() {
        return max;
    }
}
