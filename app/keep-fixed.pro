# Exporters are loaded by class name from assets/exporters.txt,
# so R8 sees no code that uses them and would remove them.
# Keep only what reflection touches: the class name of each
# Exporter implementation and its no-arg constructor.
-keep class * implements dev.shipit.r8configanalyzer.export.Exporter {
    public <init>();
}
