
plugins {
    id("com.gtnewhorizons.gtnhconvention")
    id("me.champeau.jmh") version "0.7.3"
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

sourceSets {
    named("jmh") {
        compileClasspath += sourceSets["patchedMc"].output
        runtimeClasspath += sourceSets["patchedMc"].output
    }
}

dependencies {
    add("jmhRuntimeOnly", files(sourceSets["patchedMc"].output))
    add("jmhAnnotationProcessor", "net.bytebuddy:byte-buddy:1.15.11")
}

tasks.register<Sync>("syncRwgDevJar") {
    dependsOn(tasks.named("shadowJar"))
    from(tasks.named<AbstractArchiveTask>("shadowJar").flatMap { it.archiveFile })
    into(layout.buildDirectory.dir("rwg"))
    rename { "cubicchunks-dev.jar" }
}
