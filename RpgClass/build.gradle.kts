// 공통 설정은 최상위 build.gradle.kts 에 있음
dependencies {
    compileOnly(project(":RpgStat"))
    compileOnly(project(":RpgCore"))
    compileOnly(project(":RpgSkill"))
    compileOnly(project(":RpgItem"))
}
