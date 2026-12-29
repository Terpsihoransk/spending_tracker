package spending.tracker.android.presentation.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import spending.tracker.android.R

/** Общий баннер состояния связи с сервером и синхронизации. */
@Composable
fun SyncStatusBanner(
    indicator: SyncIndicator,
    modifier: Modifier = Modifier,
) {
    val statusText = when (indicator) {
        SyncIndicator.OFFLINE -> stringResource(R.string.sync_status_offline)
        SyncIndicator.SYNCING -> stringResource(R.string.sync_status_syncing)
        SyncIndicator.NONE -> ""
    }

    // Узел live region всегда смонтирован и имеет ненулевую высоту даже при NONE:
    // узлы с нулевыми bounds TalkBack может не видеть в дереве доступности.
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 1.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = statusText
            },
        color = if (indicator == SyncIndicator.NONE) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        if (indicator != SyncIndicator.NONE) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (indicator) {
                    SyncIndicator.OFFLINE -> {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    SyncIndicator.SYNCING -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    SyncIndicator.NONE -> Unit
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
