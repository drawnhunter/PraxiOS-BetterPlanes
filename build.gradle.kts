plugins {
    java
    id("com.gradleup.shadow") version "9.3.2"
}

group = "de.praxios"
version = "1.1.1"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://jitpack.io")
    maven("https://repo.extendedclip.com/releases/")
}

val paperApi = "io.papermc.paper:paper-api:26.3.build.277-stable"
val sqliteJdbc = "org.xerial:sqlite-jdbc:3.54.1.0"

dependencies {
    compileOnly(paperApi)
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1")
    compileOnly("me.clip:placeholderapi:2.11.6")
    implementation(sqliteJdbc)
    implementation("$sqliteJdbc:natives-android")

    testImplementation(paperApi)
    testImplementation("org.junit.jupiter:junit-jupiter:6.0.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<org.gradle.api.tasks.bundling.AbstractArchiveTask> {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-classfile", "-Werror"))
}

tasks.processResources {
    val releaseVersion = project.version.toString()
    inputs.property("version", releaseVersion)
    filesMatching("plugin.yml") {
        expand("version" to releaseVersion)
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}

tasks.named<Jar>("jar") {
    archiveBaseName.set("PraxiOS-BetterPlanes")
    archiveClassifier.set("thin")
    from(rootDir.resolve("LICENSE"))
    from(rootDir.resolve("NOTICE.txt"))
}

tasks.named<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("shadowJar") {
    archiveBaseName.set("PraxiOS-BetterPlanes")
    archiveClassifier.set("")
    mergeServiceFiles()
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/SIG-*")
    from(rootDir.resolve("LICENSE"))
    from(rootDir.resolve("NOTICE.txt"))
}

tasks.named("build") {
    dependsOn(tasks.named("shadowJar"))
}
