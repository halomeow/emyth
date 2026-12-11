/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package dev.emyth.app.ui.pages.workshop

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.emyth.app.data.db.entity.WorkshopMessageEntity
import dev.emyth.app.data.db.entity.WorkshopSessionEntity
import dev.emyth.app.data.workshop.WorkshopPromptPack
import dev.emyth.app.ui.components.nav.BackButton
import dev.emyth.app.ui.theme.CustomColors
import dev.emyth.app.utils.plus
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.File02
import me.rerere.hugeicons.stroke.FileImport
import me.rerere.hugeicons.stroke.FloppyDisk
import me.rerere.hugeicons.stroke.Folder01
import me.rerere.hugeicons.stroke.Image02
import me.rerere.hugeicons.stroke.Tools
import org.koin.androidx.compose.koinViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * 工作间：
 * - 侧栏收纳施工单，每张施工单是一个独立对话
 * - 施工区用聊天页的布局，和机来回改
 * - 文件区放成品，可导入玩具箱或直接打开
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkshopPage() {
    val vm: WorkshopVM = koinViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    var tab by remember { mutableStateOf(0) }
    var input by remember { mutableStateOf("") }
    var showBlueprint by remember { mutableStateOf(false) }
    var showNewPack by remember { mutableStateOf(false) }
    var selectedPackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDelete by remember { mutableStateOf<WorkshopSessionEntity?>(null) }
    var renaming by remember { mutableStateOf<WorkshopSessionEntity?>(null) }

    // 相册图片
    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) vm.addAttachments(listOf(uri))
    }
    // 任意附件
    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) vm.addAttachments(uris)
    }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearNotice()
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearError()
        }
    }
    LaunchedEffect(state.messages.size, tab) {
        if (tab == 0 && state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("施工单", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${state.sessions.size} 张 · 点开切换",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = {
                        vm.newSession()
                        scope.launch { drawerState.close() }
                    }) {
                        Icon(HugeIcons.Add01, contentDescription = "新建施工单")
                    }
                }
                HorizontalDivider()
                if (state.sessions.isEmpty()) {
                    Text(
                        "还没有施工单，点右上角的 + 开一张。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(state.sessions, key = { it.id }) { session ->
                        SessionRow(
                            session = session,
                            selected = session.id == state.currentSessionId,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            onClick = {
                                vm.selectSession(session.id)
                                tab = 0
                                scope.launch { drawerState.close() }
                            },
                            onLongClick = { renaming = session },
                            onDelete = { pendingDelete = session },
                        )
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = {
                        vm.cleanup()
                        scope.launch { drawerState.close() }
                    }) {
                        Text("清理空施工单")
                    }
                    TextButton(onClick = {
                        showBlueprint = true
                        scope.launch { drawerState.close() }
                    }) {
                        Text("施工话术包")
                    }
                }
            }
        },
    ) {
        Scaffold(
            topBar = {
                LargeFlexibleTopAppBar(
                    title = {
                        Text(
                            state.sessions.firstOrNull { it.id == state.currentSessionId }?.title
                                ?: "工作间",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = { BackButton() },
                    actions = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(HugeIcons.Tools, contentDescription = "施工单")
                        }
                        IconButton(onClick = { vm.newSession() }) {
                            Icon(HugeIcons.Add01, contentDescription = "新建施工单")
                        }
                        IconButton(onClick = { showBlueprint = true }) {
                            Icon(HugeIcons.Copy01, contentDescription = "施工话术")
                        }
                        IconButton(onClick = { vm.cleanup() }) {
                            Icon(HugeIcons.Delete01, contentDescription = "清理")
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = CustomColors.topBarColors,
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (tab == 0) {
                    InputBar(
                        value = input,
                        onValueChange = { input = it },
                        attachments = state.attachments,
                        onPickImage = {
                            imageLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickFile = { fileLauncher.launch(arrayOf("*/*")) },
                        onRemoveAttachment = vm::removeAttachment,
                        sending = state.sending,
                        enabled = state.currentSessionId != null,
                        onSend = {
                            val text = input
                            input = ""
                            vm.send(text)
                        },
                    )
                }
            },
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = CustomColors.topBarColors.containerColor,
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("施工区") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("文件区") })
                }
                when (tab) {
                    0 -> ChatArea(
                        sessions = state.sessions,
                        currentSessionId = state.currentSessionId,
                        messages = state.messages,
                        listState = listState,
                        onDeleteMessage = vm::deleteMessage,
                        onSaveMessage = vm::saveMessageToFiles,
                        onNewSession = vm::newSession,
                    )

                    else -> FileArea(
                        files = state.files,
                        sessionId = state.currentSessionId,
                        onImport = { vm.importFile(it) },
                        onDelete = vm::deleteFile,
                        onOpen = { openFile(context, it) },
                        onRefresh = vm::refreshFiles,
                    )
                }
            }
        }
    }

    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除施工单") },
            text = {
                Text("「${pendingDelete?.title}」的对话和文件会一起删掉，删了找不回来。")
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete?.let { vm.deleteSession(it.id) }
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("算了") }
            },
        )
    }

    if (renaming != null) {
        val session = renaming!!
        var title by remember(session.id) { mutableStateOf(session.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("改个名字") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("施工单名字") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.renameSession(session.id, title)
                        renaming = null
                    },
                    enabled = title.isNotBlank(),
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text("算了") }
            },
        )
    }

    if (showBlueprint) {
        PromptPackDialog(
            packs = state.promptPacks,
            selected = selectedPackIds,
            onToggle = { id ->
                selectedPackIds =
                    if (id in selectedPackIds) selectedPackIds - id else selectedPackIds + id
            },
            onAddToInput = {
                val picked = state.promptPacks.filter { it.id in selectedPackIds }
                if (picked.isNotEmpty()) {
                    input = buildString {
                        if (input.isNotBlank()) {
                            append(input.trimEnd())
                            append("\n\n")
                        }
                        append(picked.joinToString("\n\n") { it.content })
                    }
                }
                selectedPackIds = emptySet()
                showBlueprint = false
            },
            onNew = { showNewPack = true },
            onDelete = { pack ->
                selectedPackIds = selectedPackIds - pack.id
                vm.deletePromptPack(pack.id)
            },
            onDismiss = { showBlueprint = false },
        )
    }

    if (showNewPack) {
        NewPromptPackDialog(
            onSave = { title, content ->
                vm.addPromptPack(title, content)
                showNewPack = false
            },
            onDismiss = { showNewPack = false },
        )
    }
}

@Composable
private fun SessionRow(
    session: WorkshopSessionEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    session.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    formatTime(session.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    HugeIcons.Delete01,
                    contentDescription = "删除施工单",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ChatArea(
    sessions: List<WorkshopSessionEntity>,
    currentSessionId: String?,
    messages: List<WorkshopMessageEntity>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onDeleteMessage: (String) -> Unit,
    onSaveMessage: (WorkshopMessageEntity) -> Unit,
    onNewSession: () -> Unit,
) {
    if (currentSessionId == null || sessions.isEmpty()) {
        EmptyHint(
            title = "先开一张施工单",
            body = "每张施工单都是独立对话：跟机说你要做什么，它按玩具箱的格式交付，成品自动进文件区。",
            actionText = "新建施工单",
            onAction = onNewSession,
        )
        return
    }
    if (messages.isEmpty()) {
        EmptyHint(
            title = "从这里开工",
            body = "直接说要做的东西，比如「做一个番茄钟，能后台计时，深色界面」。机知道文件该怎么摆，不用解释格式。",
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(messages, key = { it.id }) { message ->
            MessageBubble(
                message = message,
                onDelete = { onDeleteMessage(message.id) },
                onSave = { onSaveMessage(message) },
            )
        }
    }
}

@Composable
private fun MessageBubble(
    message: WorkshopMessageEntity,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    val isUser = message.role == "user"
    val container = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            color = container,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(if (isUser) 0.86f else 1f),
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                formatTime(message.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            if (!isUser) {
                TextButton(onClick = onSave) {
                    Icon(HugeIcons.FloppyDisk, null, modifier = Modifier.size(16.dp))
                    Spacer4()
                    Text("存到文件区")
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    HugeIcons.Delete01,
                    contentDescription = "删掉这条",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Spacer4() {
    androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(4.dp))
}

@Composable
private fun FileArea(
    files: List<File>,
    sessionId: String?,
    onImport: (File) -> Unit,
    onDelete: (File) -> Unit,
    onOpen: (File) -> Unit,
    onRefresh: () -> Unit,
) {
    if (sessionId == null) {
        EmptyHint(
            title = "还没有施工单",
            body = "文件挂在施工单下面，先去施工区开一张。",
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "${files.size} 个文件",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRefresh) { Text("刷新") }
            }
        }
        if (files.isEmpty()) {
            item {
                Text(
                    "文件区还是空的。机回复后点「存到文件区」，带路径的代码块会按目录结构落进来。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(files, key = { it.absolutePath }) { file ->
            val relative = file.absolutePath.substringAfter("/workshop/$sessionId/", file.name)
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            HugeIcons.Folder01,
                            null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                        ) {
                            Text(
                                relative,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                formatSize(file.length()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { onImport(file) }) {
                            Icon(HugeIcons.FileImport, null, modifier = Modifier.size(16.dp))
                            Spacer4()
                            Text("导入玩具箱")
                        }
                        TextButton(onClick = { onOpen(file) }) {
                            Icon(HugeIcons.Download01, null, modifier = Modifier.size(16.dp))
                            Spacer4()
                            Text("打开")
                        }
                        IconButton(onClick = { onDelete(file) }) {
                            Icon(
                                HugeIcons.Delete01,
                                contentDescription = "删除文件",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InputBar(
    value: String,
    onValueChange: (String) -> Unit,
    attachments: List<File>,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    onRemoveAttachment: (File) -> Unit,
    sending: Boolean,
    enabled: Boolean,
    onSend: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    attachments.forEach { file ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    file.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(start = 10.dp)
                                        .widthIn(max = 150.dp),
                                )
                                IconButton(
                                    onClick = { onRemoveAttachment(file) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        HugeIcons.Delete01,
                                        contentDescription = "移除",
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onPickImage,
                    enabled = enabled && !sending,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(HugeIcons.Image02, contentDescription = "相册图片")
                }
                IconButton(
                    onClick = onPickFile,
                    enabled = enabled && !sending,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(HugeIcons.File02, contentDescription = "附件")
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (enabled) "说清楚要做什么就行" else "先开一张施工单") },
                    enabled = enabled && !sending,
                    maxLines = 5,
                    shape = MaterialTheme.shapes.large,
                )
                FilledTonalButton(
                    onClick = onSend,
                    enabled = enabled && !sending && (value.isNotBlank() || attachments.isNotEmpty()),
                    modifier = Modifier.size(52.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    if (sending) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(HugeIcons.ArrowUp01, contentDescription = "发送")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(
    title: String,
    body: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        if (actionText != null && onAction != null) {
            FilledTonalButton(onClick = onAction) { Text(actionText) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PromptPackDialog(
    packs: List<WorkshopPromptPack>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onAddToInput: () -> Unit,
    onNew: () -> Unit,
    onDelete: (WorkshopPromptPack) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("施工话术") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    "可以多选，点「加到输入框」拼在一起，再补上你这次具体要改什么。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                packs.forEach { pack ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = pack.id in selected,
                            onCheckedChange = { onToggle(pack.id) },
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                pack.title.ifBlank { "没名字的话术" },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                pack.content.replace("\n", " ").take(56) + "…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!pack.builtin) {
                            IconButton(
                                onClick = { onDelete(pack) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    HugeIcons.Delete01,
                                    contentDescription = "删除这包",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = onNew, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(
                        HugeIcons.Add01,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(" 新建话术包", style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAddToInput, enabled = selected.isNotEmpty()) {
                Text(
                    if (selected.isEmpty()) "加到输入框" else "加到输入框（${selected.size}）"
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关掉") }
        },
    )
}

@Composable
private fun NewPromptPackDialog(
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建话术包") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("名字，比如「改记忆模块」") },
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 260.dp),
                    placeholder = { Text("整段施工指令，越具体越好") },
                    maxLines = 8,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, content) },
                enabled = title.isNotBlank() && content.isNotBlank(),
            ) { Text("存下") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("算了") }
        },
    )
}

private fun formatTime(time: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(time))

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024f / 1024f)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

private fun openFile(context: Context, file: File) {
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase())
            ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
