plugins {
    id("java")
    id("org.jetbrains.intellij.platform")
}

group = "org.objectweb.asm.idea.plugin.action"
version = "2.0.0"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        local("/Applications/Android Studio.app")
        bundledPlugin("com.intellij.java")
    }
    implementation("org.ow2.asm:asm:9.10.1")
    implementation("org.ow2.asm:asm-commons:9.10.1")
    implementation("org.ow2.asm:asm-util:9.10.1")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

intellijPlatform {
    pluginConfiguration {
        name = "ASM Bytecode Viewer Support Kotlin"
        ideaVersion {
            sinceBuild = "233"
            untilBuild = provider { null }
        }
    }
    buildSearchableOptions = false
}
