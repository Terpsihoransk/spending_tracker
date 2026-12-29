package spending.tracker.android.presentation.components

import java.math.BigDecimal
import java.time.LocalDate

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import spending.tracker.android.R
import spending.tracker.android.domain.model.SpendingSyncStatus
import spending.tracker.android.presentation.theme.SyncStatusError
import spending.tracker.android.presentation.theme.SyncStatusPending
import spending.tracker.android.presentation.theme.SyncStatusSyncing
import spending.tracker.android.util.formatMoney
import spending.tracker.android.util.formatRelativeDate

/**
 * Одна строка-карточка списка расходов согласно мокапу.
 */
@Composable
fun SpendingCard(
    amount: BigDecimal,
    categoryName: String,
    subCategoryName: String?,
    description: String?,
    date: LocalDate,
    accentColor: Color,
    syncStatus: SpendingSyncStatus = SpendingSyncStatus.SYNCED,
    lastError: String? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = stringResource(R.string.spending_delete_action),
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Цветной индикатор категории
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(accentColor, CircleShape),
            )
            Spacer(Modifier.size(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = categoryName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!subCategoryName.isNullOrBlank()) {
                    Text(
                        text = subCategoryName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                val secondary = buildString {
                    if (!description.isNullOrBlank()) append(description)
                    if (!description.isNullOrBlank()) append(" · ")
                    append(formatRelativeDate(date))
                }
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when (syncStatus) {
                    SpendingSyncStatus.PENDING -> Text(
                        text = stringResource(R.string.spending_pending_sync),
                        style = MaterialTheme.typography.labelSmall,
                        color = SyncStatusPending,
                    )
                    SpendingSyncStatus.SYNCING -> Text(
                        text = stringResource(R.string.spending_syncing),
                        style = MaterialTheme.typography.labelSmall,
                        color = SyncStatusSyncing,
                    )
                    SpendingSyncStatus.ERROR -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.spending_sync_error),
                                style = MaterialTheme.typography.labelSmall,
                                color = SyncStatusError,
                            )
                            if (!lastError.isNullOrBlank()) {
                                Text(
                                    text = lastError,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SyncStatusError,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        TextButton(
                            onClick = onRetry,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(text = stringResource(R.string.spending_retry))
                        }
                    }
                    SpendingSyncStatus.SYNCED -> Unit
                }
            }

            Text(
                text = formatMoney(amount),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Диалог подтверждения удаления расхода (долгое нажатие в списке и кнопка в шите). */
@Composable
fun DeleteSpendingDialog(
    categoryName: String,
    amountText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.spending_delete_title)) },
        text = {
            Text(
                stringResource(
                    R.string.spending_delete_message,
                    categoryName,
                    amountText,
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.spending_delete_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.spending_delete_dismiss))
            }
        },
    )
}

/** Нижняя «панель суммы» с подписью «Итого за период» и крупной цифрой. */
@Composable
fun TotalBar(
    periodLabel: String,
    total: BigDecimal,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = periodLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = formatMoney(total),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primaryContainer,
            )
        }
    }
}

/** FAB «+» с градиентом primary → tertiary. */
@Composable
fun AddSpendingFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = CircleShape,
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = stringResource(R.string.fab_add_spending),
        )
    }
}

/** Заголовок-секция для сгруппированных списков (дата, категория и т.п.). */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** Пустое состояние (для экранов со списком). */
@Composable
fun EmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
