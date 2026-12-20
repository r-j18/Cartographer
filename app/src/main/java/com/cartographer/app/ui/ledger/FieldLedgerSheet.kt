package com.cartographer.app.ui.ledger

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.AssetResolver.Keys
import com.cartographer.app.assets.LandmarkAssetRegistry
import com.cartographer.app.data.db.PracticeDayEntity
import com.cartographer.app.ui.map.LedgerEntryItem
import com.cartographer.app.ui.theme.CartographerColors
import com.cartographer.app.ui.theme.LocalCartographerFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Top-left Field Ledger modal sheet holding saved Boss Challenge drawings
 * (with 1-tap `Save to Gallery` via `MediaStore`) and an optional quiet activity log.
 */
@Composable
fun FieldLedgerSheet(
    entries: List<LedgerEntryItem>,
    practiceDays: List<PracticeDayEntity>,
    resolver: AssetResolver,
    onExportSnapshot: (LedgerEntryItem) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = CartographerColors.DraftingSheet,
                border = BorderStroke(1.2.dp, CartographerColors.ParchmentCrease),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Column(modifier = Modifier.padding(22.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = LandmarkAssetRegistry.iconPainter(resolver, Keys.IC_LEDGER_BOOK),
                                contentDescription = null,
                                tint = CartographerColors.AccentSienna,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Field Ledger",
                                style = MaterialTheme.typography.headlineMedium,
                                color = CartographerColors.InkSepia
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close Ledger",
                                tint = CartographerColors.InkSepia
                            )
                        }
                    }

                    Text(
                        text = "Saved Boss studies and quiet practice notes.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontStyle = FontStyle.Italic,
                            color = CartographerColors.PencilFaint
                        )
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = CartographerColors.ParchmentCrease.copy(alpha = 0.7f))

                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        if (entries.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = CartographerColors.ParchmentBase.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, CartographerColors.ParchmentCrease.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Your ledger pages are still blank.",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = CartographerColors.InkSepia
                                        )
                                        Text(
                                            text = "Completed Boss landmarks are pressed here with a burnt sienna seal.",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontStyle = FontStyle.Italic,
                                                color = CartographerColors.PencilFaint
                                            )
                                        )
                                    }
                                }
                            }
                        } else {
                            items(entries, key = { it.node.id }) { item ->
                                LedgerEntryCard(
                                    item = item,
                                    onExportSnapshot = { onExportSnapshot(item) }
                                )
                            }
                        }

                        if (practiceDays.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Recent Journal Entries",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CartographerColors.InkSepia
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = CartographerColors.ParchmentBase.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, CartographerColors.ParchmentCrease.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
                                        val fonts = LocalCartographerFonts.current
                                        for (day in practiceDays.takeLast(7).reversed()) {
                                            val dateText = LocalDate.ofEpochDay(day.epochDay).format(formatter)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = dateText,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = CartographerColors.InkSepia
                                                )
                                                Text(
                                                    text = "${day.drillsCompleted} ${if (day.drillsCompleted == 1) "study" else "studies"}",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = fonts.mono,
                                                        color = CartographerColors.PencilFaint
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerEntryCard(
    item: LedgerEntryItem,
    onExportSnapshot: () -> Unit
) {
    val snapshotPath = item.progress.bossSnapshotPath
    val bitmap by produceState<ImageBitmap?>(initialValue = null, snapshotPath) {
        value = if (snapshotPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val file = File(snapshotPath)
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() else null
            }
        }
    }
    val dateLabel = if (item.progress.lastPracticedEpochMs > 0L) {
        Instant.ofEpochMilli(item.progress.lastPracticedEpochMs)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    } else {
        "Recorded"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CartographerColors.ParchmentElevated,
        border = BorderStroke(1.dp, CartographerColors.ParchmentCrease),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CartographerColors.DraftingSheet),
                contentAlignment = Alignment.Center
            ) {
                val loaded = bitmap
                if (loaded != null) {
                    Image(
                        bitmap = loaded,
                        contentDescription = item.node.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(72.dp)
                    )
                } else {
                    Text(
                        text = if (item.node.isBoss) "Sealed" else "Done",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = CartographerColors.AccentSienna,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.node.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = CartographerColors.InkSepia
                )
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = CartographerColors.PencilFaint
                    )
                )
                if (!snapshotPath.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onExportSnapshot,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CartographerColors.AccentSage.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            tint = CartographerColors.AccentSage,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "Save to Gallery",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 12.sp,
                                color = CartographerColors.AccentSage
                            )
                        )
                    }
                }
            }
        }
    }
}
