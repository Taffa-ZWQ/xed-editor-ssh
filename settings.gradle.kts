rootProject.name = "Xed-Editor"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://jitpack.io")
        maven("https://oss.sonatype.org/content/repositories/snapshots/")
        maven("https://s01.oss.sonatype.org/content/repositories/snapshots")
        maven("https://repo.eclipse.org/content/groups/releases/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
        maven("https://oss.sonatype.org/content/repositories/snapshots/")
        maven("https://s01.oss.sonatype.org/content/repositories/snapshots")
        maven("https://repo.eclipse.org/content/groups/releases/")
    }
}

// Xed Lite builds only the editor core, its Compose UI and the lite app.
//
// The full Xed tree (features/terminal, terminal-emulator, proot, ...) is kept in
// the repository but left out of the settings graph: those modules run CMake and
// request NDK 28.2 at configuration time, which is what made every lite build
// depend on a working NDK download even though no native code is shipped here.
// Re-add them (and their toolchain) when they are actually ported over.
include(":editor-core")
include(":editor-ui")
include(":app-lite")

if (!file("soraX/settings.gradle.kts").exists()) {
    throw GradleException(
        """
        The 'soraX' submodule is missing or empty.
        Please run:
            git submodule update --init --recursive
        """
            .trimIndent(),
    )
}

// The included soraX build is a standalone Gradle build, so it needs the SDK path in
// its own local.properties. Mirror the one from this project automatically.
if (!file("soraX/local.properties").exists()) {
    val parentProps = file("local.properties")
    if (parentProps.exists()) {
        try {
            parentProps.copyTo(file("soraX/local.properties"))
        } catch (ignored: Exception) {
            // fall back to ANDROID_HOME / ANDROID_SDK_ROOT when copying is not possible
        }
    }
}

includeBuild("soraX") {
    dependencySubstitution {
        // The "soraX:<module>" coordinates are placeholders (see libs.versions.toml).
        // They are never published or resolved from a repository - every Xed build
        // compiles these modules directly from the soraX submodule instead.
        substitute(module("soraX:editor")).using(project(":editor"))
        substitute(module("soraX:editor-lsp")).using(project(":editor-lsp"))
        substitute(module("soraX:language-textmate")).using(project(":language-textmate"))
        substitute(module("soraX:oniguruma-native")).using(project(":oniguruma-native"))
    }
}
