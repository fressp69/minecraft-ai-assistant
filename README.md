# Minecraft AI Assistant
Fresh Fabric 1.21.11 client-only project. No JARVIS code, injection, combat automation, ShadowJar, or Kotlin Gradle scripts.

Development milestone; not a production release. Use only on worlds and SMPs where client-side assistance is permitted. All active tracking is opt-in. No seed cracking or anti-cheat bypass. The locator requires a manually supplied seed and compatible generation settings.

Build: Java 21, Gradle 9.5.1, `gradle clean build`. GitHub Actions publishes the remapped standalone development JAR after checks. Install Fabric API separately.

References: TileFinder (MIT), loaded chunk/block-entity scanning approach; SeedFinder (MIT), Java structure API; OpenUltron (Apache-2.0), local voice/instant command/streaming response design. No upstream source copied at this milestone.
