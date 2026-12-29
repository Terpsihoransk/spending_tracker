package spending.tracker.android.util

import androidx.annotation.StringRes

/** Поставщик строковых ресурсов для слоя данных без прямой зависимости от Context. */
fun interface StringProvider {
    fun get(@StringRes resId: Int): String
}
