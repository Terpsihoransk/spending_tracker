package spending.tracker.android.presentation.components

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import spending.tracker.android.R

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
class ErrorSnackbarEffectTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `repeated error with same resource shows snackbar again`() {
        val hostState = SnackbarHostState()
        var errorRes by mutableStateOf<Int?>(null)
        var shownCount = 0
        composeRule.setContent {
            SnackbarHost(hostState)
            ErrorSnackbarEffect(errorRes, hostState) {
                errorRes = null
                shownCount++
            }
        }

        composeRule.runOnIdle { errorRes = R.string.error_delete_category }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            shownCount == 1 && hostState.currentSnackbarData != null
        }
        val firstData = hostState.currentSnackbarData

        composeRule.runOnIdle { errorRes = R.string.error_delete_category }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            shownCount == 2
        }
        composeRule.waitUntil(5_000) {
            val data = hostState.currentSnackbarData
            data != null && data !== firstData
        }
        assertNotSame(firstData, hostState.currentSnackbarData)
    }

    @Test
    fun `pending error is shown again after state restoration`() {
        val restorationTester = StateRestorationTester(composeRule)
        lateinit var hostState: SnackbarHostState
        var errorRes by mutableStateOf<Int?>(null)
        restorationTester.setContent {
            val host = remember { SnackbarHostState() }
            hostState = host
            SnackbarHost(host)
            ErrorSnackbarEffect(errorRes, host) {
                errorRes = null
            }
        }

        composeRule.runOnIdle { errorRes = R.string.error_delete_category }
        composeRule.waitForIdle()
        val firstHost = hostState
        composeRule.waitUntil(5_000) {
            firstHost.currentSnackbarData != null
        }

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        val restoredHost = hostState
        assertNotSame(firstHost, restoredHost)
        composeRule.waitUntil(5_000) {
            restoredHost.currentSnackbarData != null
        }
        assertNotNull(restoredHost.currentSnackbarData)
    }
}
