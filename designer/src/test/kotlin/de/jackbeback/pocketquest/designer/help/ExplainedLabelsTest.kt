package de.jackbeback.pocketquest.designer.help

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A ratchet for Improvements.md E-02: in an editor panel that has been through the label pass, every ALL-CAPS section caption
 * must be a `HelpLabel`, not a bare `InkLabel`. Add a panel to [explained] when it is done; never remove one.
 */
class ExplainedLabelsTest {
    private val explained = listOf("ActionPanel.kt", "StatusPanel.kt", "ArchetypePanel.kt", "ItemPanel.kt", "HazardPanel.kt", "EncounterPanel.kt", "FeaturePanel.kt", "ActionUpgradePanel.kt")
    private val dir = File("src/main/kotlin/de/jackbeback/pocketquest/designer")
    private val bareCaption = Regex("""InkLabel\("[A-Z][A-Z ]+[A-Z]"""")

    @Test fun explainedPanelsHaveNoBareSectionCaptions() {
        for (name in explained) {
            val file = File(dir, name)
            check(file.exists()) { "$name not found from ${File(".").absoluteFile}" }
            val bare = bareCaption.findAll(file.readText()).map { it.value }.toList()
            assertEquals(emptyList(), bare, "$name has captions with no help")
        }
    }
}
