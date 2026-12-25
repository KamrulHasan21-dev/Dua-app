package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.DuaCollectionEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.QuranSurahEntity
import com.example.data.repository.CollectionWithCount
import com.example.ui.components.AppTopBar
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.viewmodel.MyCollectionUiState

/**
 * Screen 9 — My Collection ("আমার সংগ্রহ") matching the attached reference design:
 * top bar with ⋮ menu, pill segmented tabs ("প্রিয় দোয়া" with red heart / "সংগ্রহসমূহ" with bookmark),
 * rounded rows with red heart in soft tint circle, title, and ⋮ menu (remove / move to collection),
 * plus full custom collection CRUD (create, rename, delete, add/remove duas).
 */
@Composable
fun MyCollectionScreen(
    state: MyCollectionUiState,
    onBack: () -> Unit,
    onOpenDuaDetail: (DuaEntity) -> Unit,
    onRemoveFavorite: (DuaEntity) -> Unit,
    onSelectCollection: (String?) -> Unit,
    onCreateCollection: (String) -> Unit,
    onRenameCollection: (id: String, newName: String) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onAddDuaToCollection: (collectionId: String, duaId: String) -> Unit,
    onRemoveDuaFromCollection: (collectionId: String, duaId: String) -> Unit,
    onMoveDuaToCollection: (duaId: String, fromCollectionId: String?, toCollectionId: String) -> Unit,
    onClearStatus: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DuaCollectionEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<DuaCollectionEntity?>(null) }
    var moveDuaTarget by remember { mutableStateOf<Pair<DuaEntity, String?>?>(null) }
    var addDuaToCollectionTarget by remember { mutableStateOf<CollectionWithCount?>(null) }

    val openCollection = state.selectedCollection

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearStatus()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            AppTopBar(
                title = openCollection?.collection?.name ?: "আমার সংগ্রহ",
                onBack = {
                    if (openCollection != null) {
                        onSelectCollection(null)
                    } else {
                        onBack()
                    }
                },
                backTestTag = "my_collection_back_button",
                actions = {
                    Box {
                        IconButton(
                            onClick = { showTopMenu = true },
                            modifier = Modifier.testTag("my_collection_top_menu_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "আরও অপশন",
                            )
                        }
                        DropdownMenu(
                            expanded = showTopMenu,
                            onDismissRequest = { showTopMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("নতুন সংগ্রহ তৈরি করুন") },
                                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                                onClick = {
                                    showTopMenu = false
                                    showCreateDialog = true
                                },
                                modifier = Modifier.testTag("collection_menu_create_item"),
                            )
                            if (openCollection != null) {
                                DropdownMenuItem(
                                    text = { Text("দোয়া যোগ করুন") },
                                    leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        addDuaToCollectionTarget = openCollection
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("নাম পরিবর্তন করুন") },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        renameTarget = openCollection.collection
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("সংগ্রহ মুছুন") },
                                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        deleteTarget = openCollection.collection
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp),
            ) {
                if (openCollection == null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    // Pill segmented tabs with red heart & bookmark icons matching Screen 9
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(extra.chipTrack)
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val favSelected = selectedTab == 0
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(if (favSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { selectedTab = 0 }
                                .testTag("collection_tab_favorites"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = if (favSelected) Color.White else extra.heartRed,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "প্রিয় দোয়া",
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                    color = if (favSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        val colSelected = selectedTab == 1
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(if (colSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { selectedTab = 1 }
                                .testTag("collection_tab_groups"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (colSelected) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = null,
                                    tint = if (colSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "সংগ্রহসমূহ",
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                    color = if (colSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (selectedTab == 0) {
                        if (state.favoriteDuas.isEmpty()) {
                            EmptyCollectionState(
                                title = "এখনো কোনো প্রিয় দোয়া নেই",
                                subtitle = "দোয়া পড়ার সময় হার্ট আইকনে ট্যাপ করলে এখানে সংরক্ষিত হবে।",
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 28.dp),
                                modifier = Modifier.fillMaxSize().testTag("favorite_duas_list"),
                            ) {
                                items(state.favoriteDuas, key = { it.id }) { dua ->
                                    CollectionDuaRowCard(
                                        dua = dua,
                                        onClick = { onOpenDuaDetail(dua) },
                                        onRemove = { onRemoveFavorite(dua) },
                                        onMove = {
                                            if (state.collections.isEmpty()) {
                                                showCreateDialog = true
                                            } else {
                                                moveDuaTarget = dua to null
                                            }
                                        },
                                        removeLabel = "প্রিয় থেকে সরান",
                                    )
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("create_collection_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("নতুন সংগ্রহ তৈরি করুন")
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        if (state.collections.isEmpty()) {
                            EmptyCollectionState(
                                title = "কোনো সংগ্রহ তৈরি করা হয়নি",
                                subtitle = "সকাল, পরীক্ষা বা সফরের মতো নিজের সংগ্রহ তৈরি করে দোয়া সাজিয়ে রাখুন।",
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 28.dp),
                                modifier = Modifier.fillMaxSize().testTag("custom_collections_list"),
                            ) {
                                items(state.collections, key = { it.collection.id }) { item ->
                                    CustomCollectionRowCard(
                                        item = item,
                                        onClick = { onSelectCollection(item.collection.id) },
                                        onAddDuas = { addDuaToCollectionTarget = item },
                                        onRename = { renameTarget = item.collection },
                                        onDelete = { deleteTarget = item.collection },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Inside a specific custom collection
                    val memberIds = openCollection.duaIds.toSet()
                    val members = remember(state.allDuas, memberIds) {
                        state.allDuas.filter { it.id in memberIds }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { addDuaToCollectionTarget = openCollection },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("collection_add_dua_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("সংগ্রহে দোয়া যোগ করুন")
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (members.isEmpty()) {
                        EmptyCollectionState(
                            title = "এই সংগ্রহে কোনো দোয়া নেই",
                            subtitle = "উপরের বাটনে ট্যাপ করে দোয়া যুক্ত করুন।",
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 28.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(members, key = { it.id }) { dua ->
                                CollectionDuaRowCard(
                                    dua = dua,
                                    onClick = { onOpenDuaDetail(dua) },
                                    onRemove = { onRemoveDuaFromCollection(openCollection.collection.id, dua.id) },
                                    onMove = { moveDuaTarget = dua to openCollection.collection.id },
                                    removeLabel = "সংগ্রহ থেকে সরান",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CollectionNameDialog(
            title = "নতুন সংগ্রহ তৈরি করুন",
            confirmLabel = "তৈরি করুন",
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                showCreateDialog = false
                onCreateCollection(name)
            },
        )
    }

    renameTarget?.let { target ->
        CollectionNameDialog(
            title = "সংগ্রহের নাম পরিবর্তন",
            confirmLabel = "সংরক্ষণ করুন",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                renameTarget = null
                onRenameCollection(target.id, name)
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("সংগ্রহ মুছবেন?") },
            text = { Text("‘${target.name}’ সংগ্রহটি মুছে ফেলা হবে। মূল দোয়াগুলো মুছবে না।") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDeleteCollection(target.id)
                    },
                    modifier = Modifier.testTag("collection_delete_confirm_button"),
                ) {
                    Text("মুছুন", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("বাতিল") }
            },
        )
    }

    moveDuaTarget?.let { (dua, fromColId) ->
        AlertDialog(
            onDismissRequest = { moveDuaTarget = null },
            title = { Text("সংগ্রহে সরান") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.collections.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    moveDuaTarget = null
                                    onMoveDuaToCollection(dua.id, fromColId, item.collection.id)
                                }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(item.collection.name, modifier = Modifier.weight(1f))
                            Text(
                                text = QuranSurahEntity.toBengaliDigits(item.count),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveDuaTarget = null }) { Text("বন্ধ করুন") }
            },
        )
    }

    addDuaToCollectionTarget?.let { colItem ->
        val existingSet = colItem.duaIds.toSet()
        AlertDialog(
            onDismissRequest = { addDuaToCollectionTarget = null },
            title = { Text("দোয়া যোগ করুন") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(state.allDuas, key = { "pick_${it.id}" }) { dua ->
                        val checked = dua.id in existingSet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) {
                                        onRemoveDuaFromCollection(colItem.collection.id, dua.id)
                                    } else {
                                        onAddDuaToCollection(colItem.collection.id, dua.id)
                                    }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { wantAdd ->
                                    if (wantAdd) onAddDuaToCollection(colItem.collection.id, dua.id)
                                    else onRemoveDuaFromCollection(colItem.collection.id, dua.id)
                                },
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = dua.titleBn.ifBlank { dua.titleEn },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HorizontalDivider(color = extra.divider)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addDuaToCollectionTarget = null }) { Text("সম্পন্ন") }
            },
        )
    }
}

@Composable
private fun CollectionDuaRowCard(
    dua: DuaEntity,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onMove: () -> Unit,
    removeLabel: String,
) {
    val extra = LocalAdaptiveColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("collection_dua_row_${dua.id}"),
        shape = RoundedCornerShape(16.dp),
        color = extra.surfaceSubtle,
        border = BorderStroke(1.dp, extra.divider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(extra.heartRed.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = extra.heartRed,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = dua.titleBn.ifBlank { dua.titleEn },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("collection_dua_menu_${dua.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "আরও অপশন",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("সংগ্রহে সরান") },
                        leadingIcon = { Icon(Icons.Outlined.DriveFileMove, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onMove()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(removeLabel) },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomCollectionRowCard(
    item: CollectionWithCount,
    onClick: () -> Unit,
    onAddDuas: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("custom_collection_row_${item.collection.id}"),
        shape = RoundedCornerShape(16.dp),
        color = extra.surfaceSubtle,
        border = BorderStroke(1.dp, extra.divider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.collection.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${QuranSurahEntity.toBengaliDigits(item.count)} টি দোয়া",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("custom_collection_menu_${item.collection.name}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "সংগ্রহ অপশন",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("দোয়া যোগ করুন") },
                        leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onAddDuas()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("নাম পরিবর্তন") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                        modifier = Modifier.testTag("collection_rename_option"),
                    )
                    DropdownMenuItem(
                        text = { Text("মুছুন") },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                        modifier = Modifier.testTag("collection_delete_option"),
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("যেমন: সকালের দোয়া") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collection_name_input"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("collection_name_confirm_button"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

@Composable
private fun EmptyCollectionState(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.BookmarkBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun sampleFavDuas(): List<DuaEntity> = listOf(
    DuaEntity("f1", "মন শান্তির দোয়া", "Peace", "أَلَا بِذِكْرِ اللَّهِ", "", "", "", "13:28", "শান্তি", "", true, "", isFavorite = true),
    DuaEntity("f2", "সফরের দোয়া", "Travel", "سُبْحَانَ الَّذِي", "", "", "", "Muslim 1342", "ভ্রমণ", "", true, "", isFavorite = true),
    DuaEntity("f3", "রোগমুক্তির দোয়া", "Healing", "أَذْهِبِ الْبَأْسَ", "", "", "", "Bukhari 5743", "রোগমুক্তি", "", true, "", isFavorite = true),
)

@Preview(name = "My Collection Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun MyCollectionLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        MyCollectionScreen(
            state = MyCollectionUiState(favoriteDuas = sampleFavDuas()),
            onBack = {},
            onOpenDuaDetail = {},
            onRemoveFavorite = {},
            onSelectCollection = {},
            onCreateCollection = {},
            onRenameCollection = { _, _ -> },
            onDeleteCollection = {},
            onAddDuaToCollection = { _, _ -> },
            onRemoveDuaFromCollection = { _, _ -> },
            onMoveDuaToCollection = { _, _, _ -> },
            onClearStatus = {},
        )
    }
}

@Preview(name = "My Collection Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun MyCollectionDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        MyCollectionScreen(
            state = MyCollectionUiState(favoriteDuas = sampleFavDuas()),
            onBack = {},
            onOpenDuaDetail = {},
            onRemoveFavorite = {},
            onSelectCollection = {},
            onCreateCollection = {},
            onRenameCollection = { _, _ -> },
            onDeleteCollection = {},
            onAddDuaToCollection = { _, _ -> },
            onRemoveDuaFromCollection = { _, _ -> },
            onMoveDuaToCollection = { _, _, _ -> },
            onClearStatus = {},
        )
    }
}
