package dev.shipit.r8configanalyzer

object FlavorInfo {
    const val LABEL = "fixed"
    const val KEEP_RULE =
        "-keep class * implements ...export.Exporter { public <init>(); }"
}
