plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

val composeVersion = "1.13.0"
val ktorVersion = "3.6.3"

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "app.etsprivate.shared"

        androidResources { enable = true }
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 26
        withHostTest { isReturnDefaultValues = true }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:$composeVersion")
            implementation("org.jetbrains.compose.foundation:foundation:$composeVersion")
            implementation("org.jetbrains.compose.ui:ui:$composeVersion")
            implementation("org.jetbrains.compose.material3:material3:1.13.0")
            implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
            implementation("org.jetbrains.compose.ui:ui-backhandler:$composeVersion")
            implementation("org.jetbrains.compose.components:components-resources:$composeVersion")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.9.1")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
            api("io.ktor:ktor-client-core:$ktorVersion")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation("io.ktor:ktor-client-okhttp:$ktorVersion")
            implementation("androidx.security:security-crypto:1.1.0")
            implementation("androidx.core:core-ktx:1.20.0")
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:$ktorVersion")
        }
    }
}

abstract class GenerateStrings : DefaultTask() {
    @get:InputFile abstract val english: RegularFileProperty
    @get:InputFile abstract val french: RegularFileProperty
    @get:OutputDirectory abstract val outDir: DirectoryProperty

    private fun unescape(raw: String): String {
        var s = raw.trim()
        if (s.length >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length - 1)
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    else -> out.append(n)
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    private fun literal(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
        .replace("\n", "\\n").replace("\t", "\\t") + "\""

    private fun read(file: java.io.File): Pair<Map<String, String>, Map<String, Map<String, String>>> {
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val strings = linkedMapOf<String, String>()
        val plurals = linkedMapOf<String, Map<String, String>>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? org.w3c.dom.Element ?: continue
            val name = e.getAttribute("name")
            when (e.tagName) {
                "string" -> strings[name] = unescape(e.textContent)
                "plurals" -> {
                    val items = linkedMapOf<String, String>()
                    val children = e.getElementsByTagName("item")
                    for (j in 0 until children.length) {
                        val item = children.item(j) as org.w3c.dom.Element
                        items[item.getAttribute("quantity")] = unescape(item.textContent)
                    }
                    plurals[name] = items
                }
            }
        }
        return strings to plurals
    }

    @TaskAction
    fun run() {
        val (en, enPlurals) = read(english.get().asFile)
        val (fr, frPlurals) = read(french.get().asFile)
        val sb = StringBuilder()
        sb.append("// Generated from app/src/main/res/values*/strings.xml by :shared:generateStrings. Do not edit.\n")
        sb.append("@file:Suppress(\"unused\", \"ObjectPropertyName\")\n\npackage app.etsprivate.res\n\n")
        sb.append("import app.etsprivate.platform.isFrench\n\n")
        sb.append("object Strings {\n")
        for ((name, value) in en) {
            val french = fr[name] ?: value
            sb.append("    val $name: String get() = $name(isFrench())\n")
            sb.append("    fun $name(french: Boolean): String = if (french) ${literal(french)} else ${literal(value)}\n")
        }
        sb.append("}\n\nobject Plurals {\n")
        for ((name, items) in enPlurals) {
            val frItems = frPlurals[name] ?: items
            sb.append("    fun $name(count: Int): String = if (isFrench()) {\n")
            sb.append("        if (count == 0 || count == 1) ${literal(frItems["one"] ?: frItems.getValue("other"))} else ${literal(frItems.getValue("other"))}\n")
            sb.append("    } else {\n")
            sb.append("        if (count == 1) ${literal(items["one"] ?: items.getValue("other"))} else ${literal(items.getValue("other"))}\n")
            sb.append("    }\n")
        }
        sb.append("}\n")

        val r = StringBuilder()
        r.append("// Generated from app/src/main/res/values*/strings.xml by :shared:generateStrings. Do not edit.\n")
        r.append("@file:Suppress(\"unused\", \"ClassName\", \"ObjectPropertyName\")\n\npackage app.etsprivate.res\n\n")

        r.append("typealias R = Words\n\nobject Words {\n    val string = StringWords\n    val plurals = PluralWords\n}\n\nobject StringWords {\n")
        for (name in en.keys) r.append("    val $name = StringKey(\"$name\") { Strings.$name(it) }\n")
        r.append("}\n\nobject PluralWords {\n")
        for (name in enPlurals.keys) r.append("    val $name = PluralKey(\"$name\") { Plurals.$name(it) }\n")
        r.append("}\n")
        val dir = outDir.get().asFile.resolve("app/etsprivate/res").apply { mkdirs() }
        dir.resolve("Strings.kt").writeText(sb.toString())
        dir.resolve("R.kt").writeText(r.toString())
    }
}

val generateStrings = tasks.register<GenerateStrings>("generateStrings") {
    english.set(rootProject.file("app/src/main/res/values/strings.xml"))
    french.set(rootProject.file("app/src/main/res/values-fr/strings.xml"))
    outDir.set(layout.buildDirectory.dir("generated/strings"))
}

kotlin.sourceSets.commonMain {
    kotlin.srcDir(generateStrings.map { it.outDir })
}

compose.resources {
    publicResClass = true
    packageOfResClass = "app.etsprivate.shared.resources"
    generateResClass = always
}
