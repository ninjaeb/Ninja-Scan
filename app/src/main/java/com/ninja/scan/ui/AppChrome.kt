package com.ninja.scan.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.ninja.scan.R

/** The app icon + app name title, shared by every top-level screen's top bar. */
@Composable
fun AppTitleWithIcon(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The launcher foreground vector carries adaptive-icon safe-zone
        // padding; overdrawing a clipped circle reproduces the launcher
        // look at full glyph size.
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colorResource(R.color.ic_launcher_background)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.requiredSize(54.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(title)
    }
}

/**
 * The Drive backup cloud icon + its dropdown, shared by every top-level
 * screen's top bar so backup can be toggled, restored, or triggered
 * on-demand from either the Documents or Cards screen.
 */
@Composable
fun DriveMenuButton(
    enabled: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onToggle: () -> Unit,
    onRestore: () -> Unit,
    onBackupNow: () -> Unit,
    hasRecoveryKey: Boolean = false,
    onViewRecoveryKey: () -> Unit = {},
    onSetupRecoveryKey: () -> Unit = {},
) {
    Box {
        IconButton(onClick = { onExpandedChange(true) }) {
            Icon(
                if (enabled) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                contentDescription = stringResource(R.string.drive_backup),
                tint = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (enabled) R.string.drive_menu_disable
                            else R.string.drive_menu_enable
                        )
                    )
                },
                onClick = { onExpandedChange(false); onToggle() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.restore_from_drive)) },
                onClick = { onExpandedChange(false); onRestore() },
            )
            if (enabled) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.drive_backup_now)) },
                    onClick = { onExpandedChange(false); onBackupNow() },
                )
            }
            // Backup was already on (e.g. from before encryption existed)
            // but this device never generated/entered a recovery key, so
            // nothing actually uploads — a one-tap way to finish that
            // setup instead of the confusing "turn off, then on again".
            if (enabled && !hasRecoveryKey) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.finish_backup_setup)) },
                    onClick = { onExpandedChange(false); onSetupRecoveryKey() },
                )
            }
            if (hasRecoveryKey) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.view_recovery_key)) },
                    onClick = { onExpandedChange(false); onViewRecoveryKey() },
                )
            }
        }
    }
}

/**
 * Sun/moon icon button that switches between light and dark theme, shared
 * by every top-level screen's top bar. Shows the icon for the mode a tap
 * would switch *to*, matching common light/dark toggle conventions.
 */
@Composable
fun ThemeToggleButton(isDarkTheme: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle) {
        Icon(
            if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
            contentDescription = stringResource(
                if (isDarkTheme) R.string.switch_to_light_theme else R.string.switch_to_dark_theme
            ),
            tint = if (isDarkTheme) EditAmber else ShareBlue,
        )
    }
}

/**
 * The Documents/Cards bottom nav's selected-item colors, shared so the
 * selected tab reads as the app's brand color rather than the generic
 * Material secondary-container tint.
 */
@Composable
fun brandedNavigationItemColors(): NavigationBarItemColors = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.primary,
)

/** Windows at least this wide (tablets, unfolded foldables, large multi-window panes) get the wide layout. */
const val WIDE_LAYOUT_MIN_WIDTH_DP = 600

/** Readable cap for single-column content (forms, About, PDF pages) so it doesn't stretch across a tablet. */
val MaxContentWidth: Dp = 640.dp

/** Pure so it is unit-testable; the composable below feeds it the live window width. */
fun isWideWidth(widthDp: Int): Boolean = widthDp >= WIDE_LAYOUT_MIN_WIDTH_DP

/**
 * True when the window is wide enough for the tablet/unfolded layout.
 * Reads the *window* width, so it also reacts to a fold/unfold, rotation,
 * split-screen and freeform resizing (the Activities declare these in
 * `configChanges`, so they recompose instead of restarting).
 */
@Composable
fun isWideLayout(): Boolean = isWideWidth(LocalConfiguration.current.screenWidthDp)

/**
 * Extra horizontal padding that centers content at [max] width on wide
 * windows (0 on phones). Used instead of a wrapper Box where a long scrolling
 * Column is cheaper to pad than to re-nest.
 */
@Composable
fun centeredContentPadding(max: Dp = MaxContentWidth): Dp =
    ((LocalConfiguration.current.screenWidthDp.dp - max) / 2).coerceAtLeast(0.dp)

enum class MainDestination { Documents, Cards, About }

/**
 * Scaffold shared by the three top-level screens (Documents / Cards / About).
 * Compact windows get the usual bottom [NavigationBar]; wide windows get a
 * [NavigationRail] on the start edge instead, which is the Material
 * guidance for tablets and unfolded foldables and keeps the thumb-reach
 * bottom bar from floating far away at the bottom of a big screen.
 */
@Composable
fun MainNavScaffold(
    selected: MainDestination,
    onOpenDocuments: () -> Unit,
    onOpenCards: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val destinations = listOf(
        Triple(MainDestination.Documents, Icons.Filled.Description, R.string.nav_documents) to onOpenDocuments,
        Triple(MainDestination.Cards, Icons.Filled.ContactPage, R.string.nav_cards) to onOpenCards,
        Triple(MainDestination.About, Icons.Filled.Info, R.string.nav_about) to onOpenAbout,
    )
    if (isWideLayout()) {
        Row(modifier = modifier) {
            NavigationRail {
                Spacer(Modifier.weight(1f))
                destinations.forEach { (item, onClick) ->
                    val (destination, icon, label) = item
                    NavigationRailItem(
                        selected = destination == selected,
                        onClick = if (destination == selected) ({}) else onClick,
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(stringResource(label)) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                topBar = topBar,
                snackbarHost = snackbarHost,
                floatingActionButton = floatingActionButton,
                // The rail already drew under the start-edge system insets
                // (display cutout / gesture area); don't pad for them twice.
                contentWindowInsets = WindowInsets.systemBars
                    .only(WindowInsetsSides.End + WindowInsetsSides.Vertical),
                content = content,
            )
        }
    } else {
        Scaffold(
            modifier = modifier,
            topBar = topBar,
            snackbarHost = snackbarHost,
            floatingActionButton = floatingActionButton,
            bottomBar = {
                NavigationBar {
                    destinations.forEach { (item, onClick) ->
                        val (destination, icon, label) = item
                        NavigationBarItem(
                            selected = destination == selected,
                            onClick = if (destination == selected) ({}) else onClick,
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(stringResource(label)) },
                            colors = brandedNavigationItemColors(),
                        )
                    }
                }
            },
            content = content,
        )
    }
}

/** Item counts read from a running backup/restore WorkInfo's progress Data. */
data class SyncProgress(val current: Int, val total: Int)

/**
 * A slim label + progress bar shown under the top bar while a Drive backup
 * or restore pass is running, so "Backing up..."/"Restoring..." isn't just
 * a one-shot snackbar with no sense of how long it'll take.
 */
@Composable
fun DriveSyncProgressBar(label: String, progress: SyncProgress) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            if (progress.total > 0) "$label (${progress.current}/${progress.total})" else label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        if (progress.total > 0) {
            LinearProgressIndicator(
                progress = { progress.current.toFloat() / progress.total.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * A small dismissible one-line hint teaching the long-press-to-select
 * gesture, shown until the user closes it (tracked per-screen via
 * [HintPrefs] so it doesn't reappear once acknowledged).
 */
@Composable
fun LongPressHint(text: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.TouchApp,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.dismiss_hint),
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
