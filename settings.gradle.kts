pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "RpgPlugins"

// 새 플러그인을 만들면 폴더를 만들고 여기에 한 줄 추가
include("EconomyCorePlugin")
include("BankSystem")
include("EconomyShop")
include("TeamPlugin")
include("UtilityCore")
include("RpgStat")
include("RpgCore")
include("RpgItem")
include("RpgSkill")
include("RpgClass")
include("RpgMob")
include("RpgQuest")
include("RpgDungeon")
include("RpgHud")
include("RpgTrigger")
