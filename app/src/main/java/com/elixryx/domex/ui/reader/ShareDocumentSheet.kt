package com.elixryx.domex.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elixryx.domex.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareDocumentSheet(
    documentTitle: String,
    formatLabel: String,
    fileAvailable: Boolean,
    textAvailable: Boolean,
    summaryAvailable: Boolean,
    onShareFile: () -> Unit,
    onShareText: () -> Unit,
    onShareSummary: () -> Unit,
    onExportMarkdown: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.share_sheet_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = documentTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (fileAvailable) {
                ShareOptionTile(
                    icon = Icons.Rounded.Description,
                    title = stringResource(R.string.share_file_title, formatLabel),
                    subtitle = stringResource(R.string.share_file_subtitle),
                    testTag = "share_option_file",
                    onClick = {
                        onDismiss()
                        onShareFile()
                    },
                )
            }

            if (textAvailable) {
                ShareOptionTile(
                    icon = Icons.Rounded.TextSnippet,
                    title = stringResource(R.string.share_text_title),
                    subtitle = stringResource(R.string.share_text_subtitle),
                    testTag = "share_option_text",
                    onClick = {
                        onDismiss()
                        onShareText()
                    },
                )
            }

            if (summaryAvailable) {
                ShareOptionTile(
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(R.string.share_summary_title),
                    subtitle = stringResource(R.string.share_summary_subtitle),
                    testTag = "share_option_summary",
                    onClick = {
                        onDismiss()
                        onShareSummary()
                    },
                )
            }

            ShareOptionTile(
                icon = Icons.Rounded.FileDownload,
                title = stringResource(R.string.share_export_md_title),
                subtitle = stringResource(R.string.share_export_md_subtitle),
                testTag = "share_option_export_md",
                onClick = {
                    onDismiss()
                    onExportMarkdown()
                },
            )

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ShareOptionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
