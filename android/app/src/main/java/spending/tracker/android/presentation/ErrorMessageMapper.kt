package spending.tracker.android.presentation

import androidx.annotation.StringRes
import spending.tracker.android.R
import java.io.IOException

/**
 * Пользовательское сообщение об ошибке экрана: сетевые сбои и таймауты —
 * «Нет связи с сервером», остальное — контекстный ресурс, без технических деталей.
 */
@StringRes
internal fun Throwable.toUserMessageRes(@StringRes fallback: Int): Int =
    if (this is IOException) R.string.error_no_connection else fallback
