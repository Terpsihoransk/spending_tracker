package spending.tracker.android.presentation.components

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Показывает ошибку экрана в snackbar и сразу сбрасывает её во ViewModel.
 *
 * Ключ показанного сообщения перезапускает эффект для повторной ошибки с тем же
 * текстом, а rememberSaveable — показывает сообщение после поворота экрана.
 */
@Composable
internal fun ErrorSnackbarEffect(
    @StringRes errorMessageRes: Int?,
    snackbarHostState: SnackbarHostState,
    onErrorShown: () -> Unit,
) {
    val context = LocalContext.current
    var pendingRes by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingKey by rememberSaveable { mutableStateOf(0L) }
    var nextKey by rememberSaveable { mutableStateOf(0L) }

    LaunchedEffect(errorMessageRes) {
        errorMessageRes?.let { res ->
            nextKey += 1
            pendingKey = nextKey
            pendingRes = res
            onErrorShown()
        }
    }

    LaunchedEffect(pendingRes, pendingKey) {
        val res = pendingRes ?: return@LaunchedEffect
        val shownKey = pendingKey
        snackbarHostState.showSnackbar(context.getString(res))
        if (pendingKey == shownKey) {
            pendingRes = null
        }
    }
}
