// 공통 설정은 최상위 build.gradle.kts 에 있음
dependencies {
    compileOnly(project(":RpgStat"))
    compileOnly(project(":RpgCore"))
    compileOnly(project(":RpgMob"))
    // 서버 포트로 리소스팩을 내려 줄 때 쓴다. 마인크래프트 서버에 이미 들어 있는 것이라 jar에 넣지 않는다
    compileOnly("io.netty:netty-transport:4.2.16.Final")
}
