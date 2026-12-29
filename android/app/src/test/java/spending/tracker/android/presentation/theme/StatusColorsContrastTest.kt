package spending.tracker.android.presentation.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

/** Подписи статусов синхронизации на карточке должны проходить WCAG AA (>= 4.5:1). */
class StatusColorsContrastTest {

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val c = value.toDouble()
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun contrast(first: Color, second: Color): Double {
        val a = luminance(first)
        val b = luminance(second)
        val lighter = maxOf(a, b)
        val darker = minOf(a, b)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun `status label colors meet wcag aa contrast on surface`() {
        listOf(SyncStatusPending, SyncStatusSyncing, SyncStatusError).forEach { color ->
            val ratio = contrast(color, SurfaceDark)
            assertTrue("Contrast $ratio < 4.5 for $color", ratio >= 4.5)
        }
    }
}
