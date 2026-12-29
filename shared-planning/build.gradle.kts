import org.jetbrains.kotlin.gradle.dsl.JsModuleKind
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec

plugins {
    kotlin("multiplatform")
}

group = "com.anytypeio.anytype"
version = "0.1.0"

repositories {
    mavenCentral()
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    if (project == rootProject) {
        js {
            outputModuleName = "shared-planning"
            compilerOptions {
                moduleKind.set(JsModuleKind.MODULE_ES)
            }
            nodejs()
            binaries.library()
            generateTypeScriptDefinitions()
        }
    }
    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

if (project == rootProject) {
    extensions.configure<NodeJsEnvSpec> {
        download = false
    }
}
