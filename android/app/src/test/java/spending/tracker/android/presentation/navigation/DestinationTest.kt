package spending.tracker.android.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DestinationTest {

    @Test
    fun `first access to Spendings route keeps bottom bar items non-null`() {
        // Холодный старт с сохранённой сессией сначала берёт Spendings.route.
        assertEquals("spendings", Destination.Spendings.route)

        val items = Destination.bottomBarItems
        items.forEach { assertNotNull(it) }
        assertEquals(
            listOf("spendings", "categories", "summary", "profile"),
            items.map { it.route },
        )
    }
}
