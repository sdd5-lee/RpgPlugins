# RpgPlugins

마인크래프트 RPG 서버용 자체 플러그인 모음. 농장·경제 서버에서 쓰던 플러그인을 RPG용으로 고치고, 새 RPG 플러그인을 추가한다.
답변, 주석, 유저에게 보이는 메시지는 한국어로 쓴다.

**작업 전에 `docs/서버_전체_계획.md`를 읽는다.** 방향, 스탯 설계, 버그 목록, 만들 순서, 모듈별 상세 계획이 모두 거기에 있다.

## 구조

Gradle 멀티모듈. 공통 설정은 최상위 `build.gradle.kts`, 모듈별 파일에는 의존성만 둔다.

| 모듈 | 의존 | 역할 |
|---|---|---|
| EconomyCorePlugin | - | `IEconomyProvider` 인터페이스, 타이머, PlaceholderAPI |
| BankSystem | EconomyCorePlugin, RpgCore (RpgCore는 없어도 켜짐) | 돈, 수표. 실제 잔액을 가짐 |
| EconomyShop | EconomyCorePlugin, RpgCore, RpgItem (뒤의 둘은 없어도 켜짐) | GUI 상점. 옵션이 랜덤인 장비도 사고판다 |
| TeamPlugin | RpgCore | 파티. 초대, 파티 찾기, 점수판. 다른 모듈은 `PartyApi`를 쓴다 |
| RpgStat | - | 스탯, 레벨 포인트, 데미지 공식, 버프와 보스전 디버프 |
| RpgCore | RpgStat, EconomyCorePlugin (둘 다 없어도 켜짐) | 유저 데이터, 조건과 보상, 한 번만 주기, 안전 지급과 보관함, 전투 중 확인, 공용 창, 게임 안에서 모든 플러그인의 설정을 고치는 `/서버설정`, 모든 월드의 인벤토리 세이브와 블록 보호와 배고픔 없애기, 관리자 명령어를 모은 `/관리자` |
| RpgItem | RpgStat, RpgCore, EconomyCorePlugin, UtilityCore (뒤의 둘은 없어도 켜짐) | 장비(무기의 바탕은 모두 막대기), 등급, 랜덤 옵션, 고유 효과, 게임 안 장비 편집 창, 모든 장비를 꺼내는 `/장비보관함`, 무기의 명령어 실행, 재료, 제작과 레시피 명령어, 분해, 룬, 조각 교환 |
| RpgSkill | RpgStat, RpgCore, MythicMobs, RpgItem, TeamPlugin (뒤의 셋은 없어도 켜짐) | 직업·공용·히든 스킬의 획득과 강화, 6칸 장착, 클릭과 Q, F로 발동, 활과 지팡이의 좌클릭 기본 공격, 기본 공격과 스킬의 움직임(`motion`), 재사용 대기, 패시브. 효과는 MythicMobs 팩에 있음 |
| RpgClass | RpgStat, RpgCore, RpgSkill, RpgItem (RpgItem은 없어도 켜짐) | 직업 선택과 변경, 전직, 초월, 특화 스탯 보너스, 직업 무기 확인과 직업무기 얻기권. `class`, `class-stage` 조건을 등록해 직업 스킬을 연다 |
| RpgMob | RpgStat, RpgCore, MythicMobs, RpgItem, TeamPlugin, EconomyCorePlugin (뒤의 넷은 없어도 켜짐) | 몬스터 스탯, 전리품 주인, 경험치와 레벨업, 드롭과 행운, 사냥터와 몬스터가 나오는 자리(7×7칸, 12마리까지), 자리 비움 확인. 몬스터의 모습과 스킬은 MythicMobs 팩에 있음 |
| RpgQuest | RpgStat, RpgCore, RpgMob (RpgMob은 없어도 켜짐) | 퀘스트와 연계 퀘스트, 대화, 신화 도감, 세계 열기와 포털, 종족, 불씨와 두 결말, 게임 안 편집 창. NPC도 직접 세우고(마네킹), 우클릭하면 대화, 이동 목록, 콘솔 명령어 실행을 한다 |
| RpgDungeon | RpgStat, RpgCore, RpgItem, RpgMob, RpgQuest, TeamPlugin, RpgSkill (RpgSkill은 없어도 켜짐) | 보스 던전, 불씨, 초월 시험. 파티마다 맵의 방을 복사한 공간, 보스의 공격과 기믹, 쓰러짐, 퍼즐, 보상 상자와 하루 횟수, 게임 안 편집 창, 던전 밖에 보스를 부르는 `/던전관리 완드`. 보스의 모습은 MythicMobs 팩에 있음 |
| RpgHud | RpgStat, RpgCore, RpgMob (RpgMob은 없어도 켜짐) | 내 체력바와 버프 그림, 경험치 바와 레벨, 인벤토리의 `메뉴` 버튼과 `/메뉴`, 창과 설명창의 모습, 몬스터 체력, 리소스팩. 리소스팩은 서버 포트로 함께 내려 준다. 그림은 `RpgHud/art`의 파이썬 코드로 그리고, 창과 설명창과 메뉴의 그림은 사용자가 준 것(`src/main/resources/pictures`)을 켤 때 맞춘다. 다른 모듈은 액션바에 직접 쓰지 않고 RpgCore의 `ActionBar.send`를 쓴다 |
| RpgTrigger | RpgCore, RpgStat (RpgStat은 없어도 켜짐) | 게임 안에서 만드는 한글 명령어, 블록 클릭, 구역에 들어가기에 할 일(명령어 실행, 안내, 이동, 보상)을 붙인다. `/트리거`. 콘솔 명령어는 `rpgcore.admin.command` 권한이 있어야 넣는다 |
| UtilityCore | BankSystem, RpgStat, RpgCore (모두 없어도 켜짐) | 커스텀 인챈트, 랜덤상자, 도감, 보상테이블, 명령어블럭, 귀환권 |

맵은 `maps/ninerealms`의 파이썬 코드로 만든다(계획서 11-2, 11-3). 장소와 포털의 좌표를 바꾸면 `RpgQuest`, `RpgMob`, `RpgClass`, `RpgSkill`, `RpgDungeon`의 기본 설정도 같이 맞춘다. 월드 파일은 저장소에 넣지 않는다.

## 빌드와 배포

- 빌드: `.\gradlew.bat shadowJar`
- 어느 모듈에서 실행해도 전체를 빌드하고, 바뀐 jar만 `gradle.properties`의 `serverPlugins` 폴더로 보낸다.
- 하나라도 컴파일에 실패하면 아무것도 배포하지 않는다.
- 서버에 같은 jar가 있으면 `plugins/update`에 넣는다. 서버를 재시작해야 적용된다.
- `shadowJar`는 실제 서버 폴더를 건드린다. 컴파일만 확인할 때는 `.\gradlew.bat classes`를 쓴다.

## 규칙

- 새 모듈이나 큰 기능은 계획서 16번에 상세 계획을 쓰고 사용자 확인을 받은 뒤 코드를 쓴다. 계획 문서를 따로 만들지 않는다. [물어볼 것]은 임의로 정하지 않는다.
- 모듈끼리는 반드시 `compileOnly(project(":이름"))`으로 연결한다. `implementation`을 쓰면 클래스가 jar마다 복사돼 `getInstance()`가 null이 될 수 있다. `plugin.yml`의 `depend`나 `softdepend`도 같이 맞춘다.
- 새 모듈은 폴더를 만들고 `settings.gradle.kts`에 `include`를 추가한다.
- 공용 인터페이스를 바꾸면 그걸 쓰는 모듈까지 같은 작업에서 고친다.
- `C:\minecraftPlugins`는 예전 원본이다. 읽기만 하고 수정하지 않는다.
- 지금 API는 `spigot-api:26.3-R0.1-SNAPSHOT`, 툴체인은 Java 21이다. 서버 실행에는 Java 25가 필요하다. Paper 26.4는 알파라서 올리지 않는다.
- BetterModel API(`io.github.toxicity188:bettermodel-bukkit-api:3.8.0`)는 Java 25가 필요하다. 연결할 때 툴체인을 25로 올린다. 첫 샘플은 `crystal_golem.bbmodel`이고 애니메이션은 `idle`, `walk`, `attack`, `death`.
- 플레이어는 이름이 아니라 UUID로 저장한다.
- 아이템 구분은 표시 이름이 아니라 PersistentDataContainer 키로 한다.
- 파일 저장은 임시 파일에 쓴 뒤 교체하고, 비동기 저장은 순서를 보장한다. `ShopManager.saveConfig()`의 순번 방식을 참고한다.
- 인벤토리에 아이템을 줄 때 `addItem`이 돌려준 나머지를 반드시 처리한다.
- 전투·채굴·상호작용 이벤트는 취소된 이벤트를 무시한다(`ignoreCancelled = true`). 꼭 필요한 예외는 이유를 주석으로 남긴다.
- 관리자 명령어를 더하거나 바꾸면 `RpgCore`의 `admin-commands.yml`에도 적는다.
- 확인하지 않은 것을 된다고 말하지 않는다. 컴파일만 했으면 컴파일만 했다고 쓴다.
