import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

plugins {
    java
    id("com.gradleup.shadow") version "9.4.2" apply false
}

// 빌드는 하지만 서버에는 넣지 않을 모듈
val notDeployed = setOf("Jobs")

val deploy = tasks.register<DeployPlugins>("deploy") {
    group = "rpg"
    description = "전체 빌드가 성공하면 바뀐 jar 만 서버 plugins 폴더에 넣는다"
    serverPlugins.set(providers.gradleProperty("serverPlugins"))
}

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "com.gradleup.shadow")

    group = rootProject.group
    version = rootProject.version

    repositories {
        mavenCentral()
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
        maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
    }

    dependencies {
        "compileOnly"("org.spigotmc:spigot-api:26.3-R0.1-SNAPSHOT")
        "compileOnly"("me.clip:placeholderapi:2.11.6")
        "compileOnly"("org.jetbrains:annotations:24.1.0")
    }

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(21))
    }

    tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }

    tasks.named<ProcessResources>("processResources") {
        filteringCharset = "UTF-8"
        val props = mapOf("version" to project.version.toString())
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }

    // 버전을 올려도 파일 이름이 그대로라서 옛날 jar 가 서버에 남지 않는다
    val shadowJar = tasks.named<ShadowJar>("shadowJar") {
        archiveFileName.set("${project.name}.jar")
    }
    tasks.named("jar") { enabled = false }

    // 어느 모듈에서 shadowJar 를 눌러도 전체를 빌드하고, 바뀐 jar 만 서버로 보낸다
    shadowJar.configure { finalizedBy(":deploy") }
    if (project.name !in notDeployed) {
        deploy.configure { jars.from(shadowJar.flatMap { it.archiveFile }) }
    }
}

@DisableCachingByDefault(because = "서버 폴더로 복사")
abstract class DeployPlugins : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val jars: ConfigurableFileCollection

    @get:Input
    abstract val serverPlugins: Property<String>

    @TaskAction
    fun run() {
        val dir = File(serverPlugins.get())
        if (!dir.isDirectory) {
            throw GradleException("서버 plugins 폴더가 없습니다: $dir (gradle.properties 의 serverPlugins 확인)")
        }
        var count = 0
        for (src in jars.files.sortedBy { it.name }) {
            val live = File(dir, src.name)
            val pending = File(dir, "update/${src.name}")
            val current = if (pending.exists()) pending else live
            if (current.exists() && current.readBytes().contentEquals(src.readBytes())) continue // 바뀐 게 없음

            // 서버가 켜져 있으면 윈도우가 기존 jar 를 잠그므로 update 폴더에 넣는다.
            // 서버를 재시작하면 버킷이 plugins 로 옮겨서 적용한다.
            val target = if (live.exists()) pending else live
            target.parentFile.mkdirs()
            src.copyTo(target, overwrite = true)
            logger.lifecycle("[배포] ${target.relativeTo(dir)}")
            count++
        }
        logger.lifecycle(if (count == 0) "[배포] 바뀐 플러그인 없음" else "[배포] $count 개 완료. 서버를 재시작하면 적용됩니다.")
    }
}
