package org.rpg.rpgStat.api;

/** 일반 스탯({@link GeneralStat}), 세부 스탯({@link DetailStat}), 행운({@link DropStat})의 공통 타입. */
public sealed interface Stat permits GeneralStat, DetailStat, DropStat {

    /** 설정 파일과 저장 파일에 쓰는 이름. */
    String id();

    /** 유저에게 보이는 이름. */
    String displayName();

    /** 설정 이름이나 표시 이름으로 찾는다. 없으면 null. */
    static Stat find(String text) {
        GeneralStat general = GeneralStat.find(text);
        if (general != null) return general;
        DetailStat detail = DetailStat.find(text);
        return detail != null ? detail : DropStat.find(text);
    }
}
