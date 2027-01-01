import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.internal.os.OperatingSystem
import javax.inject.Inject

/*
 * Packages a Boot application with JavaFX for Windows (tw-docs/adr/0011): `appImage` is a folder with the program and
 * its own Java runtime, `installer` puts it into one setup file for a single user.
 */
plugins {
    id("twister.spring-conventions")
}

val appName = "Twister"
val appVersion = provider { project.version.toString().removeSuffix("-SNAPSHOT") }
val packaging = layout.projectDirectory.dir("src/windows")
val jdk = javaToolchains.compilerFor(java.toolchain).map { it.metadata.installationPath }

// The JavaFX jars are modules and go into the runtime, where JavaFX supports being; all others go on the class path.
val runtimeJars = configurations.runtimeClasspath.map { classpath ->
    classpath.incoming.artifacts.artifacts.partition { artifact ->
        (artifact.id.componentIdentifier as? ModuleComponentIdentifier)?.group == "org.openjfx"
    }
}
val javafxModules = files(runtimeJars.map { (javafx, _) -> javafx.map { it.file }.filter { it.name.endsWith("-win.jar") } })
val classPathJars = files(runtimeJars.map { (_, others) -> others.map { it.file } }) {
    // Lost by reading the files of the artifacts; without it the jars of our own modules would be missing unnoticed.
    builtBy(configurations.runtimeClasspath)
}

// What JavaFX, Spring, Hibernate and SQLite use by reflection is not found by jdeps, hence all of Java SE.
// jdk.localedata has the month names and formats of the languages other than English.
val javaModules = listOf("java.se", "jdk.localedata", "jdk.charsets", "jdk.zipfs", "jdk.unsupported", "jdk.management",
    "jdk.accessibility", "jdk.crypto.cryptoki", "jdk.crypto.mscapi")

interface Tools {
    @get:Inject
    val files: FileSystemOperations

    @get:Inject
    val archives: ArchiveOperations
}

val tools = objects.newInstance<Tools>()

fun Exec.onWindowsOnly() = doFirst {
    check(OperatingSystem.current().isWindows) { "The Windows app can only be packaged on Windows" }
}

val runtimeImage = tasks.register<Exec>("runtimeImage") {
    description = "Links a Java runtime with JavaFX and its native libraries."
    val image = layout.buildDirectory.dir("windows/runtime")
    val modules = javafxModules
    inputs.files(modules)
    inputs.property("modules", javaModules)
    inputs.property("jdk", jdk.map { it.asFile.path })
    outputs.dir(image)
    onWindowsOnly()
    doFirst {
        tools.files.delete { delete(image) }
    }
    executable = jdk.get().file("bin/jlink.exe").asFile.path
    argumentProviders.add {
        listOf(
            "--module-path", modules.asPath,
            "--add-modules", (javaModules + listOf("javafx.controls", "javafx.fxml")).joinToString(","),
            "--strip-debug", "--no-header-files", "--no-man-pages", "--strip-native-commands",
            "--compress", "zip-6",
            // They are copied beside the other libraries of the runtime below. From inside a module JavaFX would
            // unpack them into the profile.
            "--exclude-resources", "glob:/javafx.graphics/*.dll",
            "--output", image.get().asFile.path,
        )
    }
    doLast {
        tools.files.copy {
            modules.forEach { jar -> from(tools.archives.zipTree(jar)) { include("*.dll") } }
            into(image.get().dir("bin"))
            // The runtime brings the C libraries itself, and its own are the ones it was built with.
            eachFile { if (image.get().file("bin/$name").asFile.exists()) exclude() }
            includeEmptyDirs = false
        }
    }
}

val appFiles = tasks.register<Sync>("appFiles") {
    description = "Collects the jars of the app and the native library of SQLite."
    from(tasks.named<Jar>("jar"))
    from(classPathJars)
    from(provider { zipTree(classPathJars.files.single { it.name.startsWith("sqlite-jdbc") }) }) {
        include("org/sqlite/native/Windows/x86_64/*.dll")
        eachFile { path = "native/$name" }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("windows/app"))
}

val appImage = tasks.register<Exec>("appImage") {
    group = "distribution"
    description = "Builds the Windows app with its own Java runtime."
    val parent = layout.buildDirectory.dir("windows/image")
    val mainJar = tasks.named<Jar>("jar").flatMap { it.archiveFileName }
    val mainClass = "com.twister.desktop.Launcher"
    val version = appVersion
    inputs.files(runtimeImage, appFiles)
    inputs.dir(packaging)
    inputs.property("version", version)
    outputs.dir(parent)
    onWindowsOnly()
    doFirst {
        tools.files.delete { delete(parent) }
    }
    executable = jdk.get().file("bin/jpackage.exe").asFile.path
    argumentProviders.add {
        listOf(
            "--type", "app-image",
            "--name", appName,
            "--app-version", version.get(),
            "--vendor", appName,
            "--input", appFiles.get().destinationDir.path,
            "--main-jar", mainJar.get(),
            "--main-class", mainClass,
            "--runtime-image", layout.buildDirectory.dir("windows/runtime").get().asFile.path,
            "--java-options", "--enable-native-access=javafx.graphics,ALL-UNNAMED",
            "--java-options", "-Dorg.sqlite.lib.path=\$APPDIR\\native",
            "--dest", parent.get().asFile.path,
        )
    }
}
