// Measurement helper. Not part of the app build.
// Usage (after building the variants):
//   ./gradlew --no-configuration-cache \
//       --init-script tools/measure.init.gradle.kts measureR8Demo
// Prints one JSON object per variant: APK and DEX sizes, DEX class
// counts, and the R8 Configuration Analyzer scores and top rules,
// recomputed from the report's embedded data with the same formula
// the report's own JavaScript uses (100 - disallowed / live * 100).

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.util.zip.ZipFile

gradle.rootProject {
    val appDir = file("app")
    tasks.register("measureR8Demo") {
        doLast {
            val variants = listOf(
                Triple("broken", "debug", "brokenDebug"),
                Triple("fixed", "debug", "fixedDebug"),
                Triple("broken", "release", "brokenRelease"),
                Triple("fixed", "release", "fixedRelease"),
            )
            val results = mutableListOf<Map<String, Any?>>()
            for ((flavor, type, name) in variants) {
                val apk = File(
                    appDir,
                    "build/outputs/apk/$flavor/$type/app-$flavor-$type.apk",
                )
                val report = File(
                    appDir,
                    "build/outputs/mapping/$name/configanalyzer.html",
                )
                if (!apk.exists()) {
                    continue
                }
                val entry = mutableMapOf<String, Any?>()
                entry["variant"] = name
                entry["apkBytes"] = apk.length()
                var dexBytes = 0L
                var classCount = 0
                var appClassCount = 0
                ZipFile(apk).use { zip ->
                    val dexEntries = zip.entries()
                        .toList()
                        .filter { Regex("classes\\d*\\.dex").matches(it.name) }
                    for (e in dexEntries) {
                        val dex = zip.getInputStream(e).use { it.readBytes() }
                        dexBytes += dex.size
                        val names = dexClassDescriptors(dex)
                        classCount += names.size
                        appClassCount += names.count {
                            it.startsWith("Ldev/shipit/r8configanalyzer/")
                        }
                    }
                }
                entry["dexBytes"] = dexBytes
                entry["dexClassCount"] = classCount
                entry["readableAppClassCount"] = appClassCount
                if (report.exists()) {
                    entry["analyzer"] = analyze(report)
                }
                results += entry
            }
            println(JsonOutput.prettyPrint(JsonOutput.toJson(results)))
        }
    }
}

fun u32(dex: ByteArray, offset: Int): Int {
    return (dex[offset].toInt() and 0xFF) or
        ((dex[offset + 1].toInt() and 0xFF) shl 8) or
        ((dex[offset + 2].toInt() and 0xFF) shl 16) or
        ((dex[offset + 3].toInt() and 0xFF) shl 24)
}

fun dexClassDescriptors(dex: ByteArray): List<String> {
    val stringIdsOff = u32(dex, 0x3C)
    val typeIdsOff = u32(dex, 0x44)
    val classDefsSize = u32(dex, 0x60)
    val classDefsOff = u32(dex, 0x64)
    return List(classDefsSize) { index ->
        val classIdx = u32(dex, classDefsOff + index * 32)
        val descriptorIdx = u32(dex, typeIdsOff + classIdx * 4)
        var p = u32(dex, stringIdsOff + descriptorIdx * 4)
        while (dex[p].toInt() and 0x80 != 0) {
            p++
        }
        p++
        var end = p
        while (dex[end].toInt() != 0) {
            end++
        }
        String(dex, p, end - p, Charsets.UTF_8)
    }
}

@Suppress("UNCHECKED_CAST")
fun analyze(report: File): Map<String, Any?> {
    val html = report.readText()
    val start = html.indexOf("<script id=\"keepradius-data\"")
    val jsonStart = html.indexOf('>', start) + 1
    val jsonEnd = html.indexOf("</script>", jsonStart)
    val data = JsonSlurper()
        .parseText(html.substring(jsonStart, jsonEnd)) as Map<String, Any?>
    val build = data["buildInfo"] as Map<String, Number>
    val liveClasses = build["liveClassCount"]!!.toInt()
    val liveFields = build["liveFieldCount"]!!.toInt()
    val liveMethods = build["liveMethodCount"]!!.toInt()
    val live = liveClasses + liveFields + liveMethods
    val constraints = (data["keepConstraintsTable"] as List<Map<String, Any?>>)
        .associate {
            val list = it["constraints"] as List<String>? ?: emptyList()
            (it["id"] as Number).toInt() to list
        }
    val rules = data["keepRuleKeepRadiusTable"] as List<Map<String, Any?>>
    val ruleConstraint = rules.associate {
        (it["id"] as Number).toInt() to (it["constraintsId"] as Number).toInt()
    }
    val globals = (data["globalKeepRuleKeepRadiusTable"] as List<Map<String, Any?>>?)
        ?.map { it["source"] } ?: emptyList()
    fun disallowed(kind: String, global: String): Int {
        if (global in globals) {
            return live
        }
        var count = 0
        for (table in listOf("keptClassInfoTable", "keptFieldInfoTable", "keptMethodInfoTable")) {
            val items = data[table] as List<Map<String, Any?>>? ?: emptyList()
            for (item in items) {
                val keptBy = item["keptBy"] as List<Number>? ?: emptyList()
                val all = keptBy.flatMap {
                    constraints[ruleConstraint[it.toInt()]] ?: emptyList()
                }
                if (kind in all) {
                    count++
                }
            }
        }
        return count
    }
    fun score(kind: String, global: String): Double {
        val raw = 100.0 - disallowed(kind, global) * 100.0 / live
        return Math.round(raw * 10) / 10.0
    }
    val files = (data["fileOriginTable"] as List<Map<String, Any?>>)
        .associate {
            val maven = it["mavenCoordinate"] as Map<String, Any?>?
            val label = if (maven != null) {
                "${maven["groupId"]}:${maven["artifactId"]}:${maven["version"]}"
            } else {
                val path = it["filename"].toString()
                val inApp = path.indexOf("/demo/")
                if (inApp >= 0) {
                    path.substring(inApp + 6)
                } else {
                    path.substringAfterLast('/')
                }
            }
            (it["id"] as Number).toInt() to label
        }
    val ranked = rules.map { rule ->
        val radius = rule["keepRadius"] as Map<String, List<Any?>>
        val c = radius["classKeepRadius"]?.size ?: 0
        val f = radius["fieldKeepRadius"]?.size ?: 0
        val m = radius["methodKeepRadius"]?.size ?: 0
        val origin = rule["origin"] as Map<String, Any?>?
        val fileId = (origin?.get("fileOriginId") as Number?)?.toInt()
        mapOf(
            "rule" to rule["source"],
            "origin" to files[fileId],
            "tags" to rule["tags"],
            "classes" to c,
            "fields" to f,
            "methods" to m,
            "total" to c + f + m,
        )
    }.sortedByDescending { it["total"] as Int }
    return mapOf(
        "live" to mapOf(
            "classes" to liveClasses,
            "fields" to liveFields,
            "methods" to liveMethods,
        ),
        "shrinkingScore" to score("DONT_SHRINK", "-dontshrink"),
        "optimizationScore" to score("DONT_OPTIMIZE", "-dontoptimize"),
        "obfuscationScore" to score("DONT_OBFUSCATE", "-dontobfuscate"),
        "ruleCount" to rules.size,
        "topRules" to ranked.take(5),
    )
}
