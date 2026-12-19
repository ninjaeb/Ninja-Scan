package com.ninja.scan.trash

import android.content.Context
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ninja.scan.DocScannerApp
import com.ninja.scan.R
import com.ninja.scan.data.ScanDocument
import com.ninja.scan.ui.DestructiveRed
import com.ninja.scan.ui.EditAmber
import com.ninja.scan.ui.centeredContentPadding
import com.ninja.scan.ui.theme.DocScannerTheme
import com.ninja.scan.ui.theme.LocalePrefs
import com.ninja.scan.ui.theme.ThemePrefs
import com.ninja.scan.util.TRASH_RETENTION_DAYS
import com.ninja.scan.util.TrashPolicy
import kotlinx.coroutines.launch

/** Lists deleted scans so they can be restored, or deleted for good. */
class TrashActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocalePrefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as DocScannerApp).repository
        setContent {
            DocScannerTheme(darkTheme = ThemePrefs.isDark(this)) {
                val scans by repository.trashedScans.collectAsState(initial = emptyList())
                val scope = rememberCoroutineScope()
                TrashScreen(
                    scans = scans,
                    onBack = { finish() },
                    onRestore = { scan -> scope.launch { repository.restoreFromTrash(listOf(scan.id)) } },
                    onDeleteForever = { scan -> scope.launch { repository.deleteScans(listOf(scan)) } },
                    onEmpty = { scope.launch { repository.emptyTrash() } },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrashScreen(
    scans: List<ScanDocument>,
    onBack: () -> Unit,
    onRestore: (ScanDocument) -> Unit,
    onDeleteForever: (ScanDocument) -> Unit,
    onEmpty: () -> Unit,
) {
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<ScanDocument?>(null) }
    val now = remember(scans) { System.currentTimeMillis() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.recycle_bin)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    if (scans.isNotEmpty()) {
                        IconButton(onClick = { confirmEmpty = true }) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = stringResource(R.string.empty_bin),
                                tint = DestructiveRed,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (scans.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.recycle_bin_empty, TRASH_RETENTION_DAYS),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 16.dp + centeredContentPadding(),
                    vertical = 16.dp,
                ),
            ) {
                items(scans, key = { it.id }) { scan ->
                    val context = LocalContext.current
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(scan.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                                Text(
                                    Formatter.formatShortFileSize(context, scan.sizeBytes) + " · " +
                                        stringResource(
                                            R.string.days_left,
                                            TrashPolicy.daysLeft(scan.deletedAt ?: now, now),
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onRestore(scan) }) {
                                Icon(Icons.Filled.Restore, contentDescription = stringResource(R.string.restore), tint = EditAmber)
                            }
                            IconButton(onClick = { confirmDelete = scan }) {
                                Icon(
                                    Icons.Filled.DeleteForever,
                                    contentDescription = stringResource(R.string.delete_forever),
                                    tint = DestructiveRed,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text(stringResource(R.string.empty_bin_title)) },
            text = { Text(stringResource(R.string.empty_bin_body, scans.size)) },
            confirmButton = {
                TextButton(onClick = { confirmEmpty = false; onEmpty() }) {
                    Text(stringResource(R.string.empty_bin), color = DestructiveRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    confirmDelete?.let { scan ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.delete_forever_title)) },
            text = { Text(stringResource(R.string.delete_forever_body, scan.title)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; onDeleteForever(scan) }) {
                    Text(stringResource(R.string.delete_forever), color = DestructiveRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
