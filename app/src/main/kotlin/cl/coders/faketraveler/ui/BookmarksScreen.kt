package cl.coders.faketraveler.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.coders.faketraveler.R
import cl.coders.faketraveler.data.db.Bookmark
import cl.coders.faketraveler.engine.geo.GeoPoint
import cl.coders.faketraveler.engine.geo.format
import cl.coders.faketraveler.ui.theme.CoordinateStyle

@Composable
fun BookmarksScreen(vm: LibraryViewModel, onBack: () -> Unit, onSelect: (Bookmark) -> Unit) {
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    SubScreen(stringResource(R.string.bookmarks), onBack, rememberUndoSnackbar(vm)) { padding ->
        if (bookmarks?.isEmpty() == true) EmptyText(R.string.bookmarks_empty, padding)
        LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            items(bookmarks.orEmpty(), key = { it.id }) { bookmark ->
                BookmarkRow(bookmark, Modifier.animateItem(), { onSelect(bookmark) }) { vm.delete(bookmark) }
            }
        }
    }
}

@Composable
private fun BookmarkRow(bookmark: Bookmark, modifier: Modifier, onClick: () -> Unit, onDelete: () -> Unit) {
    val delete = stringResource(R.string.delete)
    // Not the rememberSaveable version: undo brings the row back under the same key, which would
    // restore it as swiped away and delete it again.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    SwipeToDismissBox(
        state = state,
        onDismiss = { onDelete() },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error).padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(painterResource(R.drawable.ic_delete), null, tint = MaterialTheme.colorScheme.onError)
            }
        },
        enableDismissFromStartToEnd = false,
        modifier = modifier,
    ) {
        ListItem(
            headlineContent = { Text(bookmark.name) },
            supportingContent = { Text(GeoPoint(bookmark.lat, bookmark.lon).format(), style = CoordinateStyle) },
            modifier = Modifier.clickable(onClick = onClick).semantics {
                // A swipe cannot be performed with a screen reader.
                customActions = listOf(
                    CustomAccessibilityAction(delete) {
                        onDelete()
                        true
                    },
                )
            },
        )
    }
}

@Composable
fun EmptyText(text: Int, padding: PaddingValues) = Box(Modifier.fillMaxSize().padding(padding), Alignment.TopCenter) {
    Text(stringResource(text), Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Deleting is immediate; this is the way back. */
@Composable
fun rememberUndoSnackbar(vm: LibraryViewModel): SnackbarHostState {
    val host = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val deleted by vm.deleted.collectAsStateWithLifecycle()
    LaunchedEffect(deleted) {
        val item = deleted ?: return@LaunchedEffect
        val result = host.showSnackbar(
            message = resources.getString(R.string.deleted, item.name),
            actionLabel = resources.getString(R.string.undo),
            duration = SnackbarDuration.Long,
        )
        vm.onDeletedShown(undo = result == SnackbarResult.ActionPerformed)
    }
    return host
}
