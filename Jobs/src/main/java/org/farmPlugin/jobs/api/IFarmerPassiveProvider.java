package org.farmPlugin.jobs.api;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * UtilityCore(수확의낫 등 인챈트 시스템)처럼 다른 플러그인이
 * "이 플레이어가 지금 농부 직업이면 이 블록에 대해 농부 패시브를 발동시켜줘"
 * 라고 요청할 수 있도록 만든 소프트 의존성용 서비스 인터페이스.
 *
 * JobAndBagPlugin이 org.bukkit.plugin.ServicesManager 에 이 인터페이스의
 * 구현체(JobPassiveListener)를 등록해두면, 다른 플러그인은 컴파일 타임에만
 * 이 인터페이스를 참조하고, 런타임에는 ServicesManager.getRegistration()으로
 * 조회해서 사용한다. JobAndBagPlugin이 설치되어 있지 않거나 서비스가
 * 등록되지 않은 경우 조회 결과가 null이 되므로, 호출 측은 null 체크만으로
 * 안전하게 무시(no-op)할 수 있다 — 하드 의존성 없이 느슨하게 연결된다.
 */
public interface IFarmerPassiveProvider {

    /**
     * 지정한 플레이어가 현재 농부 직업일 때만 해당 블록(작물)에 대한
     * 농부 패시브(추가 드랍 / 럭키박스 / 퀄리티 푸드 등)를 적용한다.
     * 농부 직업이 아니거나 해당 블록에 대응하는 기믹이 없으면 아무 일도
     * 하지 않고 false를 반환한다.
     *
     * @param player   대상 플레이어
     * @param block    수확된(또는 수확되는) 블록
     * @param blockKey block.getType().getKey().toString() 형태의 블록 키
     * @return 실제로 농부 패시브 로직이 적용되었으면 true
     */
    boolean applyFarmerPassive(Player player, Block block, String blockKey);

    /**
     * 작물 블록 키(예: vinery:white_grape_bush)를 실제 드랍/지급되어야 할
     * 열매 아이템 ID(예: vinery:white_grape)로 변환한다. 매핑이 없으면
     * 전달받은 blockKey를 그대로 돌려준다.
     *
     * 이 매핑 테이블은 JobAndBagPlugin 한 곳에만 존재하며, 다른 플러그인은
     * (JobAndBagPlugin이 없어도 안전하게) 이 메서드를 통해서만 조회한다 —
     * 매핑을 여러 플러그인에 중복해서 들고 있지 않기 위함.
     */
    String getCropItemId(String blockKey);
}