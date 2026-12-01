# Exporters are loaded by class name from assets/exporters.txt,
# so R8 sees no code that uses them and would remove them.
# The quick fix: keep the whole app package, every member.
# Nothing under this package is shrunk, optimized or renamed.
-keep class dev.shipit.r8configanalyzer.** {
    *;
}
