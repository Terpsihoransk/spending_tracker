package spending.tracker.android.presentation.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
class SyncStatusBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `live region node has non zero bounds even when indicator is NONE`() {
        composeRule.setContent { SyncStatusBanner(indicator = SyncIndicator.NONE) }

        val node = composeRule
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode()

        assertEquals(LiveRegionMode.Polite, node.config[SemanticsProperties.LiveRegion])
        assertTrue("height=${node.size.height}", node.size.height > 0)
        assertTrue("width=${node.size.width}", node.size.width > 0)
    }

    @Test
    fun `live region content description updates when status becomes offline`() {
        var indicator by mutableStateOf(SyncIndicator.NONE)
        composeRule.setContent { SyncStatusBanner(indicator = indicator) }

        composeRule.onNodeWithContentDescription("")
            .assertExists()

        composeRule.runOnIdle { indicator = SyncIndicator.OFFLINE }
        composeRule.onNodeWithContentDescription("Нет связи с сервером")
            .assertIsDisplayed()
    }
}
