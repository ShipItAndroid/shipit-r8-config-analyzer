package dev.shipit.r8configanalyzer.probe

import android.content.Context
import dev.shipit.r8configanalyzer.export.Order
import java.io.File
import java.util.zip.ZipFile

data class ApkReport(
    val apkBytes: Long,
    val dexBytes: Long,
    val dexClassCount: Int,
    val readableAppClassCount: Int,
    val sampleClassName: String,
    val deadCode: List<DeadCodeProbe>,
)

data class DeadCodeProbe(
    val className: String,
    val shipped: Boolean,
)

class ApkInspector(private val context: Context) {

    fun inspect(): ApkReport {
        val apk = File(context.applicationInfo.sourceDir)
        var dexBytes = 0L
        var classCount = 0
        var readableCount = 0
        ZipFile(apk).use { zip ->
            val dexEntries = zip.entries()
                .toList()
                .filter { DEX_NAME.matches(it.name) }
            for (entry in dexEntries) {
                val dex = zip.getInputStream(entry).use { it.readBytes() }
                val descriptors = DexReader(dex).classDescriptors()
                dexBytes += dex.size
                classCount += descriptors.size
                readableCount += descriptors.count {
                    it.startsWith(APP_PACKAGE_DESCRIPTOR)
                }
            }
        }
        return ApkReport(
            apkBytes = apk.length(),
            dexBytes = dexBytes,
            dexClassCount = classCount,
            readableAppClassCount = readableCount,
            sampleClassName = Order::class.java.name,
            deadCode = probeDeadCode(),
        )
    }

    // Names come from an asset so R8 cannot see these lookups.
    private fun probeDeadCode(): List<DeadCodeProbe> {
        val names = context.assets
            .open("probes.txt")
            .bufferedReader()
            .readLines()
            .filter { it.isNotBlank() }
        return names.map { name ->
            val shipped = try {
                Class.forName(name.trim())
                true
            } catch (e: ClassNotFoundException) {
                false
            }
            DeadCodeProbe(name.substringAfterLast('.'), shipped)
        }
    }

    private companion object {
        val DEX_NAME = Regex("classes\\d*\\.dex")
        const val APP_PACKAGE_DESCRIPTOR = "Ldev/shipit/r8configanalyzer/"
    }
}

/**
 * Minimal DEX reader: walks class_defs -> type_ids -> string_ids
 * to list each class descriptor, e.g. "Lcom/example/Foo;".
 */
private class DexReader(private val dex: ByteArray) {

    fun classDescriptors(): List<String> {
        val stringIdsOff = u32(0x3C)
        val typeIdsOff = u32(0x44)
        val classDefsSize = u32(0x60)
        val classDefsOff = u32(0x64)
        return List(classDefsSize) { index ->
            val classIdx = u32(classDefsOff + index * CLASS_DEF_SIZE)
            val descriptorIdx = u32(typeIdsOff + classIdx * 4)
            val dataOff = u32(stringIdsOff + descriptorIdx * 4)
            readString(dataOff)
        }
    }

    private fun readString(offset: Int): String {
        var position = offset
        while (dex[position].toInt() and 0x80 != 0) {
            position++
        }
        position++
        var end = position
        while (dex[end].toInt() != 0) {
            end++
        }
        return String(dex, position, end - position, Charsets.UTF_8)
    }

    private fun u32(offset: Int): Int {
        return (dex[offset].toInt() and 0xFF) or
            ((dex[offset + 1].toInt() and 0xFF) shl 8) or
            ((dex[offset + 2].toInt() and 0xFF) shl 16) or
            ((dex[offset + 3].toInt() and 0xFF) shl 24)
    }

    private companion object {
        const val CLASS_DEF_SIZE = 32
    }
}
