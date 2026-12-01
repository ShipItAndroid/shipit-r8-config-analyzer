# One broad keep rule undid R8

A small Compose app that loads two "exporter" classes by name from
`assets/exporters.txt`. R8 cannot see that reflection, so the app
needs a keep rule. The two product flavors differ in one file only:

| Flavor | Keep file | Rule |
| --- | --- | --- |
| `broken` | `app/keep-broken.pro` | `-keep class dev.shipit.r8configanalyzer.** { *; }` |
| `fixed` | `app/keep-fixed.pro` | `-keep class * implements dev.shipit.r8configanalyzer.export.Exporter { public <init>(); }` |

Both flavors work: the exporters load in both. The difference is
what else the rule drags along.

## What breaks

The package-wide rule keeps every class in the app package, with every
member, unshrunk, unoptimized and with its original name. That includes
code nothing calls any more (`legacy/Legacy.kt`). Nothing fails at
build time or at runtime, so nobody notices.

The R8 Configuration Analyzer (AGP 9.3+; this project uses AGP 9.5.2)
writes a report during every R8 build. It ranks this rule first,
tags it `PACKAGE_WIDE`, and shows it keeps 29 classes, 91 fields and
253 methods (373 items; the next-largest rule keeps 130).

## Reproduce

```
./gradlew assembleBrokenDebug assembleFixedDebug
```

The debug build type is configured like release (R8 on, resource
shrinking on, not debuggable, debug-signed) so the installed APK is the
optimized one. Release builds come out the same size.

Install each APK and tap:

- **Inspect APK**: reads the installed APK and its DEX files on the
  device. Shows APK size, DEX size, the number of classes in the DEX,
  how many app classes kept readable names, the runtime name of the
  `Order` class, and whether three unused legacy classes shipped.
- **Run exporters**: loads the exporters by class name and runs them,
  to prove the keep rule still does its job.

Analyzer report:

```
./gradlew :app:analyzeBrokenReleaseR8Config
# -> app/build/reports/r8/r8-config-analyzer-brokenRelease.html
```

It is also written automatically during any R8 build to
`app/build/outputs/mapping/<variant>/configanalyzer.html`.

## The fix

Keep only what reflection touches: the class name and no-arg
constructor of each `Exporter` implementation (`app/keep-fixed.pro`).
Everything else in the app package is shrunk, optimized and renamed
again, and the legacy classes are removed (`usage.txt` lists them).

## Measured (3 clean builds, identical each time)

| | broken | fixed |
| --- | ---: | ---: |
| APK bytes | 1,559,766 | 1,543,378 |
| DEX bytes | 1,365,784 | 1,341,260 |
| Classes in DEX | 1,739 | 1,700 |
| App classes with readable names | 29 | 3 |
| Analyzer shrinking score | 97.9% | 98.9% |
| Analyzer optimization score | 97.4% | 98.4% |
| Analyzer obfuscation score | 98.0% | 99.0% |

The demo's own code is small next to Compose, so the absolute saving
is small (16,388 bytes of APK). The rule covers essentially all code in
the app package; in a real app its cost grows with that code. See
`measurements.json` for method and raw values. To re-measure:

```
./gradlew assembleBrokenDebug assembleFixedDebug \
    assembleBrokenRelease assembleFixedRelease
./gradlew --no-configuration-cache \
    --init-script tools/measure.init.gradle.kts measureR8Demo
```

## Sources

- R8 Configuration Analyzer:
  https://developer.android.com/topic/performance/app-optimization/r8-configuration-analyzer
- Keep rule best practices:
  https://developer.android.com/topic/performance/app-optimization/keep-rules-best-practices
- Adding keep rules:
  https://developer.android.com/topic/performance/app-optimization/add-keep-rules
