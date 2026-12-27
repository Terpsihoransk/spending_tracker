package spending.tracker.android.presentation.screen.email

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import spending.tracker.android.data.local.prefs.SessionManager
import spending.tracker.android.domain.usecase.SyncUserUseCase
import spending.tracker.android.fakes.FakeUserRepository
import java.io.IOException
import java.net.InetSocketAddress

/**
 * Тесты экрана входа: пользователь видит понятное сообщение об ошибке сети
 * без URL и технических деталей (SPT-10).
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    manifest = Config.NONE,
    application = spending.tracker.android.TestApplication::class,
)
@OptIn(ExperimentalCoroutinesApi::class)
class EmailEntryViewModelTest {

    private val repo = FakeUserRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): EmailEntryViewModel {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return EmailEntryViewModel(SyncUserUseCase(repo), SessionManager(context))
    }

    @Test
    fun `connect timeout shows human readable message without technical details`() = runTest {
        repo.failSyncWith = ConnectTimeoutException(
            "Connect timeout has expired [url=http://10.0.2.2:8081/api/v1/user, connect_timeout=30000 ms]",
            null,
        )
        val viewModel = createViewModel()
        viewModel.onEmailChange("user@example.com")
        viewModel.submit {}

        val state = viewModel.state.value
        assertFalse(state.isSubmitting)
        assertEquals(
            "Не удалось подключиться к серверу. Проверьте подключение и попробуйте ещё раз.",
            state.errorMessage,
        )
    }

    @Test
    fun `io failure shows network message`() = runTest {
        repo.failSyncWith = IOException("Connection refused")
        val viewModel = createViewModel()
        viewModel.onEmailChange("user@example.com")
        viewModel.submit {}

        assertEquals(
            "Не удалось подключиться к серверу. Проверьте подключение и попробуйте ещё раз.",
            viewModel.state.value.errorMessage,
        )
    }

    @Test
    fun `unexpected failure does not leak technical details`() = runTest {
        repo.failSyncWith = IllegalStateException("boom http://10.0.2.2:8081/api/v1/user")
        val viewModel = createViewModel()
        viewModel.onEmailChange("user@example.com")
        viewModel.submit {}

        val message = viewModel.state.value.errorMessage
        assertFalse(message!!.contains("http://"))
        assertEquals("Не удалось войти. Попробуйте ещё раз.", message)
    }

    @Test
    fun `client error shows server unavailable message`() = runTest {
        repo.failSyncWith = httpError(HttpStatusCode.BadRequest)
        val viewModel = createViewModel()
        viewModel.onEmailChange("user@example.com")
        viewModel.submit {}

        assertEquals("Сервер недоступен. Попробуйте позже.", viewModel.state.value.errorMessage)
    }

    @Test
    fun `server error shows server unavailable message`() = runTest {
        repo.failSyncWith = httpError(HttpStatusCode.InternalServerError)
        val viewModel = createViewModel()
        viewModel.onEmailChange("user@example.com")
        viewModel.submit {}

        assertEquals("Сервер недоступен. Попробуйте позже.", viewModel.state.value.errorMessage)
    }

    private fun httpError(status: HttpStatusCode): Throwable {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.sendResponseHeaders(status.value, -1)
            exchange.close()
        }
        server.start()
        val client = HttpClient(OkHttp) { expectSuccess = true }
        return try {
            runBlocking {
                runCatching { client.get("http://127.0.0.1:${server.address.port}/") }
                    .exceptionOrNull()
                    ?: error("Expected HTTP exception for status ${status.value}")
            }
        } finally {
            client.close()
            server.stop(0)
        }
    }
}
