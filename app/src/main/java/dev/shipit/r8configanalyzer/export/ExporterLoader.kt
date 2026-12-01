package dev.shipit.r8configanalyzer.export

import android.content.Context

sealed interface LoadResult {
    data class Loaded(val exporter: Exporter) : LoadResult

    data class Failed(
        val className: String,
        val error: String,
    ) : LoadResult
}

class ExporterLoader(private val context: Context) {

    fun loadAll(): List<LoadResult> {
        val classNames = context.assets
            .open("exporters.txt")
            .bufferedReader()
            .readLines()
            .filter { it.isNotBlank() }
        return classNames.map { load(it.trim()) }
    }

    private fun load(className: String): LoadResult {
        return try {
            val exporter = Class.forName(className)
                .getDeclaredConstructor()
                .newInstance() as Exporter
            LoadResult.Loaded(exporter)
        } catch (e: ReflectiveOperationException) {
            LoadResult.Failed(className, e.toString())
        }
    }
}
