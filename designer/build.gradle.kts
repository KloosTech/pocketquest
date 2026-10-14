plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kompound)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.serialization)
    application
}

kotlin {
    // Bumped from 11 to 21 (JBR's supported ceiling per docs) so `:designer:hotRun` can run on
    // the JetBrains Runtime Compose Hot Reload needs for enhanced class redefinition — this
    // module's own choice, isolated from every other module (all still pinned at 11 per the
    // pass-10 cross-JDK lesson): a JDK 21 JVM runs JDK-11-targeted bytecode from :core:*/:ui/:data
    // fine (forward compatible), it's only the reverse direction (an 11 JVM loading 21-targeted
    // classes) that breaks, and nothing else loads :designer's own compiled classes.
    jvmToolchain(21)
}

dependencies {
    // doc16: "the desktop target can depend on :core:rules, so the encounter editor can actually
    // run preview() on an action and show the numbers" — a deliberate, doc-sanctioned exception to
    // doc01 rule 6's ":ui is the only module allowed to import Compose": that rule governs the
    // player-facing :app/:ui graph, :designer is a sibling authoring tool outside it, same as how
    // v1's own designer was never part of its player-facing app either.
    implementation(projects.core.model)
    implementation(projects.core.rules)
    implementation(projects.core.content)
    // docs/59-action-upgrades.md's Test Upgrade Event button: offerUpgradeOptions/candidateUpgrades
    // live in :core:run (alongside RunState/PartyMember, the layer that actually owns action
    // upgrades) — not transitively available via :ui below, which only `implementation`s it.
    implementation(projects.core.run)
    implementation(libs.kotlinx.serialization.json)
    // The user asked for an in-place "Playtest" launcher rather than a separate build/run step —
    // that means opening the real battle window, which means depending on :ui itself (its desktop
    // target), pulling in :data/:core:ai transitively too. A further, larger extension of the same
    // doc16-sanctioned exception above: :designer stays outside the player-facing graph, but now
    // also consumes it, the same way v1's designer previewed real gameplay screens.
    implementation(projects.ui)
    implementation(libs.kotlinx.coroutines.core)

    // docs/56-mcp-editor-server.md: the embedded MCP server — Ktor's Netty engine hosts the
    // Streamable HTTP transport the official Kotlin MCP SDK wires up via its `mcpStreamableHttp { }`
    // plugin. Purely additive to this module's existing doc16-sanctioned exceptions above; none of
    // this reaches :app/:ui.
    implementation(platform(libs.ktor.bom))
    implementation(libs.mcp.kotlin.server)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)

    implementation(compose.desktop.currentOs)
    implementation(compose.foundation)
    implementation(compose.runtime)
    implementation(compose.ui)
    implementation(libs.kompound)
    implementation(libs.kompound.graph)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.reflect)
    @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
    testImplementation(compose.uiTest)
}

tasks.test { useJUnitPlatform() }

application {
    mainClass.set("de.jackbeback.pocketquest.designer.MainKt")
}
