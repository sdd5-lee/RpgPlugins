// 공통 설정은 최상위 build.gradle.kts 에 있음
repositories {
    maven("https://mvn.lumine.io/repository/maven-public/") // MythicMobs
}

dependencies {
    compileOnly(project(":RpgStat"))
    compileOnly(project(":RpgCore"))
    compileOnly(project(":RpgItem"))
    compileOnly(project(":TeamPlugin"))
    compileOnly(project(":EconomyCorePlugin"))
    compileOnly("io.lumine:Mythic-Dist:5.14.0") { isTransitive = false }
}
