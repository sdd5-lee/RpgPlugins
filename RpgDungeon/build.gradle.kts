// 공통 설정은 최상위 build.gradle.kts 에 있음
dependencies {
    compileOnly(project(":RpgStat"))
    compileOnly(project(":RpgCore"))
    compileOnly(project(":RpgItem"))
    compileOnly(project(":RpgMob"))
    compileOnly(project(":RpgQuest"))
    compileOnly(project(":RpgSkill"))
    compileOnly(project(":TeamPlugin"))
}
