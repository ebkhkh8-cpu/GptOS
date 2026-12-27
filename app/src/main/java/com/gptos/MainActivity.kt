package com.gptos

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private data class VFile(val id: String, val name: String, val folder: Boolean, val parent: String, val body: String = "", val deleted: Boolean = false)
private fun collectSubtree(files: List<VFile>, rootId: String): Set<String> {
    val result = mutableSetOf<String>()
    val pending = ArrayDeque<String>()
    pending.add(rootId)
    while (pending.isNotEmpty()) {
        val current = pending.removeFirst()
        if (result.add(current)) files.filter { it.parent == current }.forEach { pending.add(it.id) }
    }
    return result
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GptOS() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GptOS() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gptos", 0) }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
    var wallpaper by remember { mutableIntStateOf(prefs.getInt("wallpaper", 0)) }
    var currentApp by rememberSaveable { mutableStateOf("Home") }
    var showControlCenter by rememberSaveable { mutableStateOf(false) }
    var currentFolder by rememberSaveable { mutableStateOf("root") }
    BackHandler(enabled = currentApp != "Home" || currentFolder != "root") {
        when {
            currentApp == "Editor" -> currentApp = "Files"
            currentApp == "Files" && currentFolder != "root" -> currentFolder = "root"
            else -> currentApp = "Home"
        }
    }
    var editingId by rememberSaveable { mutableStateOf("") }
    var noteText by remember { mutableStateOf(prefs.getString("quick_note", "") ?: "") }
    var browserUrl by remember { mutableStateOf("https://www.wikipedia.org") }
    var score by remember { mutableIntStateOf(prefs.getInt("arcade_score", 0)) }
    LaunchedEffect(score) { prefs.edit().putInt("arcade_score", score).apply() }
    val installed = remember {
        mutableStateListOf<String>().apply {
            val saved = prefs.getString("installed", null)
            if (saved == null) addAll(listOf("Virtual Machine", "Files", "Notes", "Calculator", "Browser", "Games", "Settings", "Task Manager"))
            else addAll(saved.split("|").filter { it.isNotBlank() })
            if ("Virtual Machine" !in this) add(0, "Virtual Machine")
            if ("Recycle Bin" !in this) add("Recycle Bin")
        }
    }
    val files = remember {
        mutableStateListOf<VFile>().apply {
            val raw = prefs.getString("vfs", null)
            if (raw.isNullOrBlank()) {
                add(VFile("folder-docs", "Documents", true, "root"))
                add(VFile("folder-pictures", "Pictures", true, "root"))
                add(VFile("folder-projects", "Projects", true, "root"))
                add(VFile("welcome", "Welcome.txt", false, "folder-docs", "Welcome to GptOS!\n\nThis is your virtual file system. Create folders, write notes and customize your desktop."))
                add(VFile("todo", "Ideas.txt", false, "folder-projects", "Build something brilliant."))
            } else {
                runCatching {
                    val array = JSONArray(raw)
                    for (i in 0 until array.length()) {
                        val o = array.getJSONObject(i)
                        add(VFile(o.getString("id"), o.getString("name"), o.getBoolean("folder"), o.optString("parent", "root"), o.optString("body", ""), o.optBoolean("deleted", false)))
                    }
                }
            }
        }
    }
    LaunchedEffect(files.size, files.joinToString { it.id + it.name + it.body + it.parent + it.deleted }) {
        val array = JSONArray()
        files.forEach { f ->
            array.put(JSONObject().put("id", f.id).put("name", f.name).put("folder", f.folder).put("parent", f.parent).put("body", f.body).put("deleted", f.deleted))
        }
        prefs.edit().putString("vfs", array.toString()).apply()
    }
    LaunchedEffect(installed.toList()) { prefs.edit().putString("installed", installed.joinToString("|")).apply() }
    LaunchedEffect(dark) { prefs.edit().putBoolean("dark", dark).apply() }
    LaunchedEffect(wallpaper) { prefs.edit().putInt("wallpaper", wallpaper).apply() }
    val colors = listOf(
        listOf(Color(0xFF101A35), Color(0xFF263F72), Color(0xFF5376A9)),
        listOf(Color(0xFF1B1638), Color(0xFF49366E), Color(0xFF9273B7)),
        listOf(Color(0xFF092C2B), Color(0xFF176B65), Color(0xFF64A99B)),
        listOf(Color(0xFF302019), Color(0xFF74422F), Color(0xFFC28B60))
    )
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFF9BB8FF), secondary = Color(0xFFB7C7E8),
        background = Color(0xFF0B1020), surface = Color(0xFF151D30),
        surfaceVariant = Color(0xFF222D43)
    ) else lightColorScheme(
        primary = Color(0xFF345BA8), secondary = Color(0xFF526B91),
        background = Color(0xFFF2F5FB), surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE2E9F5)
    )

    MaterialTheme(colorScheme = scheme) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val desktop = maxWidth >= 700.dp
            Row(Modifier.fillMaxSize().background(scheme.background)) {
                if (desktop) {
                    Column(
                        Modifier.width(224.dp).fillMaxHeight().padding(14.dp)
                            .clip(RoundedCornerShape(28.dp)).background(scheme.surface).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(colors[wallpaper]))) {
                                Icon(Icons.Filled.Computer, null, Modifier.align(Alignment.Center), tint = Color.White)
                            }
                            Column {
                                Text("GptOS", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                Text("Virtual workspace", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("WORKSPACE", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                        NavItem("Home", currentApp, { currentApp = it }, Icons.Filled.Home)
                        installed.forEach { app -> NavItem(app, currentApp, { currentApp = it }, appIcon(app)) }
                        Spacer(Modifier.weight(1f))
                        NavItem("Settings", currentApp, { currentApp = it }, Icons.Filled.Settings)
                        Text("GptOS 1.0 • Android", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = if (desktop) 22.dp else 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!desktop) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(colors[wallpaper]))) {
                                Icon(Icons.Filled.Computer, null, Modifier.align(Alignment.Center), tint = Color.White)
                            }
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(currentApp, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text(if (desktop) "Your space. Your rules." else "GptOS virtual system", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("●", color = Color(0xFF5AD6A0), fontSize = 12.sp)
                        Spacer(Modifier.width(6.dp))
                        Text("Online", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Box {
                            IconButton(onClick = { showControlCenter = true }) {
                                Icon(Icons.Filled.Tune, contentDescription = "Control center")
                            }
                            DropdownMenu(expanded = showControlCenter, onDismissRequest = { showControlCenter = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (dark) "Switch to light theme" else "Switch to dark theme") },
                                    leadingIcon = { Icon(Icons.Filled.DarkMode, null) },
                                    onClick = { dark = !dark; showControlCenter = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Next wallpaper") },
                                    leadingIcon = { Icon(Icons.Filled.Wallpaper, null) },
                                    onClick = { wallpaper = (wallpaper + 1) % colors.size; showControlCenter = false }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Open Settings") },
                                    leadingIcon = { Icon(Icons.Filled.Settings, null) },
                                    onClick = { currentApp = "Settings"; showControlCenter = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("App Store") },
                                    leadingIcon = { Icon(Icons.Filled.Store, null) },
                                    onClick = { currentApp = "Store"; showControlCenter = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Task Manager") },
                                    leadingIcon = { Icon(Icons.Filled.Memory, null) },
                                    onClick = { currentApp = "Task Manager"; showControlCenter = false }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .35f))
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (currentApp) {
                            "Home" -> HomeScreen(
                                colors[wallpaper], installed, noteText,
                                onOpen = { currentApp = it },
                                onNote = { noteText = it; prefs.edit().putString("quick_note", it).apply() }
                            )
                            "Virtual Machine" -> VirtualMachineScreen()
                            "Files" -> FilesScreen(files.filter { !it.deleted }, currentFolder,
                                onFolder = { currentFolder = it },
                                onBack = { currentFolder = "root" },
                                onCreateFolder = { files.add(VFile("f" + System.currentTimeMillis(), "New folder", true, currentFolder)) },
                                onCreateFile = { val id = "d" + System.currentTimeMillis(); files.add(VFile(id, "New document.txt", false, currentFolder, "")); editingId = id; currentApp = "Editor" },
                                onEdit = { editingId = it; currentApp = "Editor" },
                                onDelete = { id ->
                                    val pending = ArrayDeque<String>()
                                    pending.add(id)
                                    val removeIds = mutableSetOf<String>()
                                    while (pending.isNotEmpty()) {
                                        val current = pending.removeFirst()
                                        if (removeIds.add(current)) {
                                            files.filter { it.parent == current }.forEach { pending.add(it.id) }
                                        }
                                    }
                                    files.indices.forEach { index -> if (files[index].id in removeIds) files[index] = files[index].copy(deleted = true) }
                                }
                            )
                            "Editor" -> {
                                val index = files.indexOfFirst { it.id == editingId }
                                if (index >= 0) EditorScreen(files[index], onSave = { updated -> files[index] = updated; currentApp = "Files" }, onCancel = { currentApp = "Files" })
                                else EmptyScreen("File not found", "It may have been deleted.")
                            }
                            "Notes" -> NotesScreen(noteText, onChange = { noteText = it; prefs.edit().putString("quick_note", it).apply() })
                            "Calculator" -> CalculatorScreen()
                            "Settings" -> SettingsScreen(dark, wallpaper, onDark = { dark = it }, onWallpaper = { wallpaper = it }, onReset = { currentApp = "Home" })
                            "Store" -> StoreScreen(installed, onInstall = { if (it !in installed) installed.add(it) }, onOpen = { currentApp = it })
                            "Games" -> GameScreen(score, onScore = { score++ }, onReset = { score = 0 })
                            "Browser" -> BrowserScreen(browserUrl, onUrl = { browserUrl = it })
                            "Task Manager" -> TaskScreen(currentApp, installed, onOpen = { currentApp = it }, onUninstall = { app -> installed.remove(app); if (currentApp == app) currentApp = "Home" })
                            "Recycle Bin" -> RecycleBinScreen(files, onRestore = { id ->
                                val ids = collectSubtree(files, id)
                                files.indices.forEach { index -> if (files[index].id in ids) files[index] = files[index].copy(deleted = false) }
                            }, onPurge = { id ->
                                val ids = collectSubtree(files, id)
                                files.removeAll { it.id in ids }
                            })
                            "About" -> EmptyScreen("About GptOS", "GptOS is a virtual operating system that runs inside Android. It includes a persistent virtual file system and responsive phone/desktop interfaces.")
                            else -> EmptyScreen("App unavailable", "Open the App Store to install more apps.")
                        }
                    }
                    if (desktop) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
                                .clip(RoundedCornerShape(22.dp)).background(scheme.surface).padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("Home", "Files", "Browser", "Notes", "Games", "Store", "Recycle Bin").forEach { app ->
                                val selected = currentApp == app
                                Column(
                                    Modifier.padding(horizontal = 5.dp).clip(RoundedCornerShape(13.dp))
                                        .background(if (selected) scheme.primary.copy(alpha = .14f) else Color.Transparent)
                                        .clickable { currentApp = app }.padding(horizontal = 11.dp, vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(appIcon(app), contentDescription = app, tint = if (selected) scheme.primary else scheme.onSurfaceVariant)
                                    Text(app, fontSize = 9.sp, color = if (selected) scheme.primary else scheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                    if (!desktop) {
                        NavigationBar(containerColor = scheme.surface) {
                            val nav = listOf("Home", "Files", "Store", "Games", "Settings")
                            nav.forEach { item ->
                                NavigationBarItem(
                                    selected = currentApp == item,
                                    onClick = { currentApp = item },
                                    icon = { Icon(appIcon(item), contentDescription = item) },
                                    label = { Text(item, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItem(label: String, selected: String, onSelect: (String) -> Unit, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    NavigationDrawerItem(
        label = { Text(label, fontWeight = if (selected == label) FontWeight.SemiBold else FontWeight.Normal) },
        selected = selected == label,
        onClick = { onSelect(label) },
        icon = { Icon(icon, null) },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun appIcon(app: String) = when (app) {
    "Home" -> Icons.Filled.Home
    "Virtual Machine" -> Icons.Filled.Computer
    "Files" -> Icons.Filled.Folder
    "Recycle Bin" -> Icons.Filled.Delete
    "Store" -> Icons.Filled.Store
    "Games" -> Icons.Filled.SportsEsports
    "Settings" -> Icons.Filled.Settings
    "Notes" -> Icons.Filled.EditNote
    "Calculator" -> Icons.Filled.Calculate
    "Browser" -> Icons.Filled.Language
    "Task Manager" -> Icons.Filled.Memory
    else -> Icons.Filled.Apps
}

@Composable
private fun HomeScreen(gradient: List<Color>, installed: List<String>, note: String, onOpen: (String) -> Unit, onNote: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(gradient)).padding(22.dp)) {
                Column(Modifier.align(Alignment.CenterStart)) {
                    Text("Welcome back", color = Color.White.copy(alpha = .8f), fontSize = 13.sp)
                    Text("Make room for ideas.", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("Your virtual desktop is ready.", color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
                }
                Icon(Icons.Filled.Widgets, null, Modifier.align(Alignment.BottomEnd).size(64.dp), tint = Color.White.copy(alpha = .35f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WidgetCard("Storage", "Virtual files", Icons.Filled.Folder, Modifier.weight(1f)) { onOpen("Files") }
                WidgetCard("Apps", "${installed.size} installed", Icons.Filled.Apps, Modifier.weight(1f)) { onOpen("Store") }
                WidgetCard("System", "Running", Icons.Filled.Memory, Modifier.weight(1f)) { onOpen("Task Manager") }
            }
        }
        item { Text("Quick launch", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                installed.chunked(3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.forEach { app ->
                            Surface(onClick = { onOpen(app) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                                Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(appIcon(app), null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(6.dp))
                                    Text(app, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                        repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            Text("Sticky note", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(note, onNote, Modifier.fillMaxWidth(), placeholder = { Text("Write a quick thought…") }, minLines = 2, maxLines = 4)
        }
    }
}

@Composable
private fun WidgetCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FilesScreen(files: List<VFile>, folder: String, onFolder: (String) -> Unit, onBack: () -> Unit, onCreateFolder: () -> Unit, onCreateFile: () -> Unit, onEdit: (String) -> Unit, onDelete: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (folder != "root") OutlinedButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, null); Text("Root") }
            Button(onClick = onCreateFolder) { Icon(Icons.Filled.CreateNewFolder, null); Text("Folder") }
            OutlinedButton(onClick = onCreateFile) { Icon(Icons.Filled.Add, null); Text("File") }
        }
        Spacer(Modifier.height(12.dp))
        Text(if (folder == "root") "This device • Virtual storage" else "Folder", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        val entries = files.filter { it.parent == folder }
        if (entries.isEmpty()) EmptyScreen("Nothing here yet", "Create a folder or a text document to get started.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(entries, key = { it.id }) { file ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (file.folder) Icons.Filled.Folder else Icons.Filled.Description, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(27.dp))
                        Column(Modifier.weight(1f).clickable { if (file.folder) onFolder(file.id) else onEdit(file.id) }.padding(start = 12.dp, top = 7.dp, bottom = 7.dp)) {
                            Text(file.name, fontWeight = FontWeight.SemiBold)
                            Text(if (file.folder) "Folder" else "Text document", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDelete(file.id) }) { Icon(Icons.Filled.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecycleBinScreen(files: SnapshotStateList<VFile>, onRestore: (String) -> Unit, onPurge: (String) -> Unit) {
    val deleted = files.filter { it.deleted }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.primary)
            Text(" Recycle Bin", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("${deleted.size} items", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
        Text("Deleted items stay here until you permanently remove them.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        if (deleted.isEmpty()) EmptyScreen("Recycle Bin is empty", "Deleted files and folders will appear here.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(deleted, key = { it.id }) { file ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (file.folder) Icons.Filled.Folder else Icons.Filled.Description, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(file.name, fontWeight = FontWeight.SemiBold)
                            Text(if (file.folder) "Folder" else "Text document", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onRestore(file.id) }) { Icon(Icons.Filled.Restore, "Restore") }
                        IconButton(onClick = { onPurge(file.id) }) { Icon(Icons.Filled.DeleteForever, "Delete permanently", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorScreen(file: VFile, onSave: (VFile) -> Unit, onCancel: () -> Unit) {
    var name by remember(file.id) { mutableStateOf(file.name) }
    var body by remember(file.id) { mutableStateOf(file.body) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onCancel) { Icon(Icons.Filled.Close, null); Text("Cancel") }
            Spacer(Modifier.weight(1f))
            Button(onClick = { onSave(file.copy(name = name.ifBlank { "Untitled.txt" }, body = body)) }) { Icon(Icons.Filled.Save, null); Text("Save") }
        }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("File name") }, singleLine = true)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(body, { body = it }, Modifier.fillMaxSize(), label = { Text("Content") }, placeholder = { Text("Start writing…") })
    }
}

@Composable
private fun NotesScreen(note: String, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Quick Notes", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Autosaved on this device", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(note, onChange, Modifier.fillMaxSize(), placeholder = { Text("Capture an idea…") })
    }
}

@Composable
private fun CalculatorScreen() {
    var display by remember { mutableStateOf("0") }
    var stored by remember { mutableDoubleStateOf(0.0) }
    var operation by remember { mutableStateOf("") }
    var fresh by remember { mutableStateOf(true) }
    val keys = listOf("7","8","9","÷","4","5","6","×","1","2","3","−","C","0",".","+")
    fun calculate(left: Double, right: Double, op: String): Double? = when (op) {
        "+" -> left + right
        "−" -> left - right
        "×" -> left * right
        "÷" -> if (right != 0.0) left / right else null
        else -> right
    }
    fun format(value: Double): String =
        if (!value.isFinite()) "Error" else value.toBigDecimal().stripTrailingZeros().toPlainString()
    fun press(key: String) {
        when (key) {
            "C" -> { display = "0"; stored = 0.0; operation = ""; fresh = true }
            "+", "−", "×", "÷" -> {
                val current = display.toDoubleOrNull() ?: 0.0
                if (operation.isNotEmpty() && !fresh) {
                    val result = calculate(stored, current, operation)
                    if (result == null || !result.isFinite()) {
                        display = "Error"; stored = 0.0; operation = ""; fresh = true
                        return
                    }
                    stored = result
                    display = format(result)
                } else if (operation.isEmpty()) {
                    stored = current
                }
                operation = key
                fresh = true
            }
            else -> if (fresh) {
                display = if (key == ".") "0." else key
                fresh = false
            } else if (key == "." && "." in display) {
                Unit
            } else {
                display = if (display == "0" && key != ".") key else display + key
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).padding(20.dp), contentAlignment = Alignment.BottomEnd) {
            Text(display, fontSize = 42.sp, fontWeight = FontWeight.Light)
        }
        Button(onClick = {
            if (operation.isNotEmpty()) {
                val current = display.toDoubleOrNull() ?: 0.0
                val result = calculate(stored, current, operation)
                display = if (result == null || !result.isFinite()) "Error" else format(result)
                stored = result ?: 0.0
                operation = ""
            }
            fresh = true
        }, modifier = Modifier.fillMaxWidth()) { Text("=  Calculate", fontSize = 18.sp) }
        keys.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    OutlinedButton(onClick = { press(key) }, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(15.dp)) { Text(key, fontSize = 20.sp) }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(dark: Boolean, wallpaper: Int, onDark: (Boolean) -> Unit, onWallpaper: (Int) -> Unit, onReset: () -> Unit) {
    val names = listOf("Midnight blue", "Violet haze", "Ocean green", "Warm sunset")
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Dark appearance", fontWeight = FontWeight.Bold); Text("Comfortable low-light interface", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Switch(dark, onDark)
            }
        }
        Text("Desktop wallpaper", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        names.forEachIndexed { index, name ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).clickable { onWallpaper(index) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(54.dp, 38.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(when(index) {
                    0 -> listOf(Color(0xFF101A35), Color(0xFF5376A9))
                    1 -> listOf(Color(0xFF1B1638), Color(0xFF9273B7))
                    2 -> listOf(Color(0xFF092C2B), Color(0xFF64A99B))
                    else -> listOf(Color(0xFF302019), Color(0xFFC28B60))
                })))
                Text(name, Modifier.weight(1f).padding(start = 12.dp))
                if (wallpaper == index) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("System", fontWeight = FontWeight.Bold)
                Text("GptOS 1.3 • Virtual Android environment", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onReset) { Text("Return to desktop") }
            }
        }
    }
}

@Composable
private fun StoreScreen(installed: List<String>, onInstall: (String) -> Unit, onOpen: (String) -> Unit) {
    val catalog = listOf(
        "Virtual Machine" to "Configure and boot your virtual guest computer",
        "Files" to "Browse your virtual documents and folders",
        "Notes" to "A simple autosaving notebook",
        "Calculator" to "Everyday calculations",
        "Browser" to "Open websites from your workspace",
        "Games" to "Mini games and score tracking",
        "Task Manager" to "View active GptOS modules",
        "Settings" to "Personalize your system"
    )
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        item { Text("GptOS Store", fontSize = 20.sp, fontWeight = FontWeight.Bold); Text("A small collection of built-in apps", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(catalog) { (name, description) ->
            Card(shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(appIcon(name), null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(name, fontWeight = FontWeight.Bold)
                        Text(description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (name in installed) TextButton(onClick = { onOpen(name) }) { Text("Open") }
                    else Button(onClick = { onInstall(name) }) { Text("Install") }
                }
            }
        }
    }
}

@Composable
private fun GameScreen(score: Int, onScore: () -> Unit, onReset: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("GptOS Arcade", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("Tap Challenge", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("YOUR SCORE", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(score.toString(), fontSize = 56.sp, fontWeight = FontWeight.Bold)
                Button(onClick = onScore, modifier = Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(18.dp)) { Text("TAP!", fontSize = 24.sp, fontWeight = FontWeight.Bold) }
                TextButton(onClick = onReset) { Text("Reset score") }
            }
        }
        Text("A tiny built-in game. Your score stays while the app is open.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BrowserScreen(url: String, onUrl: (String) -> Unit) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(url) }
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, pageUrl: String) {
                    address = pageUrl
                    onUrl(pageUrl)
                }
            }
            loadUrl(if (url.startsWith("http://") || url.startsWith("https://")) url else "https://www.wikipedia.org")
        }
    }
    DisposableEffect(webView) {
        onDispose { webView.stopLoading(); webView.destroy() }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                address, { address = it }, Modifier.weight(1f),
                singleLine = true, label = { Text("Search or enter address") },
                leadingIcon = { Icon(Icons.Filled.Language, null) }
            )
            Button(onClick = {
                val value = address.trim()
                val target = when {
                    value.startsWith("https://") || value.startsWith("http://") -> value
                    value.contains(".") && !value.contains(" ") -> "https://$value"
                    else -> "https://www.google.com/search?q=" + Uri.encode(value)
                }
                webView.loadUrl(target)
            }) { Icon(Icons.Filled.ArrowForward, "Go") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { if (webView.canGoBack()) webView.goBack() }, modifier = Modifier.weight(1f)) { Icon(Icons.Filled.ArrowBack, null); Text("Back") }
            OutlinedButton(onClick = { webView.reload() }, modifier = Modifier.weight(1f)) { Icon(Icons.Filled.Refresh, null); Text("Reload") }
            OutlinedButton(onClick = { if (webView.canGoForward()) webView.goForward() }, modifier = Modifier.weight(1f)) { Icon(Icons.Filled.ArrowForward, null); Text("Forward") }
        }
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
            update = { }
        )
    }
}

@Composable
private fun TaskScreen(current: String, installed: List<String>, onOpen: (String) -> Unit, onUninstall: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("App manager", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("${installed.size} installed apps • select one to switch to it", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(installed, key = { it }) { app ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface).clickable { onOpen(app) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(appIcon(app), null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(app, fontWeight = FontWeight.SemiBold)
                        Text(if (current == app) "Currently open" else "Installed", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (current == app) Icon(Icons.Filled.CheckCircle, "Current app", tint = Color(0xFF45B987))
                    else Icon(Icons.Filled.ChevronRight, "Open app", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (app !in listOf("Home", "Files", "Settings", "Recycle Bin")) {
                        IconButton(onClick = { onUninstall(app) }) { Icon(Icons.Filled.DeleteOutline, "Uninstall $app", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        Text("Tap an app to open it. Optional apps can be removed with the trash icon.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


@Composable
private fun VirtualMachineScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gptos_vm", 0) }
    var name by remember { mutableStateOf(prefs.getString("name", "GptOS Guest") ?: "GptOS Guest") }
    var cpu by remember { mutableFloatStateOf(prefs.getInt("cpu", 2).toFloat()) }
    var ram by remember { mutableFloatStateOf(prefs.getInt("ram", 2048).toFloat()) }
    var disk by remember { mutableFloatStateOf(prefs.getInt("disk", 32).toFloat()) }
    var running by remember { mutableStateOf(prefs.getBoolean("running", false)) }
    var guestApp by rememberSaveable { mutableStateOf("Desktop") }
    val guestApps = listOf("Files", "Terminal", "Settings", "Browser", "Notes", "Games")
    val guestFiles = remember {
        mutableStateListOf<String>().apply {
            val saved = prefs.getString("guest_files", null)
            if (saved.isNullOrBlank()) addAll(listOf("/home/user", "/home/user/Documents", "/home/user/Downloads", "/home/user/Projects", "/home/user/Documents/Welcome.txt"))
            else runCatching { val a = JSONArray(saved); for (i in 0 until a.length()) add(a.getString(i)) }
        }
    }
    var terminalInput by rememberSaveable { mutableStateOf("") }
    val terminalOutput = remember { mutableStateListOf("GptOS Guest Shell 1.0", "Type 'help' to see available virtual commands.") }
    var guestNote by remember { mutableStateOf(prefs.getString("guest_note", "Welcome to your guest machine.") ?: "") }
    var guestArcadeScore by remember { mutableIntStateOf(prefs.getInt("guest_arcade_score", 0)) }
    val commandHistory = remember { mutableStateListOf<String>() }
    fun saveGuestFiles() {
        val array = JSONArray()
        guestFiles.forEach { array.put(it) }
        prefs.edit().putString("guest_files", array.toString()).apply()
    }
    fun runGuestCommand(raw: String) {
        val command = raw.trim()
        if (command.isEmpty()) return
        terminalOutput.add("guest@ gptos:~$ $command")
        commandHistory.add(command)
        val parts = command.split(Regex("\\s+"), limit = 2)
        val arg = parts.getOrElse(1) { "" }.trim()
        when (parts[0].lowercase()) {
            "help" -> terminalOutput.add("help, uname, whoami, hostname, pwd, ls, mkdir NAME, touch NAME, rm NAME, cat NAME, echo TEXT, history, clear, date, free, df")
            "whoami" -> terminalOutput.add("user")
            "hostname" -> terminalOutput.add("gptos-guest")
            "history" -> terminalOutput.addAll(commandHistory.mapIndexed { index, item -> "${index + 1}  $item" })
            "echo" -> terminalOutput.add(arg)
            "cat" -> if (arg.isBlank()) terminalOutput.add("usage: cat NAME") else {
                val target = "/home/user/$arg"
                if (target.endsWith("Welcome.txt")) terminalOutput.add("Welcome to your GptOS virtual guest.")
                else if (target in guestFiles) terminalOutput.add("$arg: empty virtual file")
                else terminalOutput.add("cat: no such virtual file")
            }
            "uname" -> terminalOutput.add("GptOS-Guest 1.0 virtual-kernel aarch64")
            "pwd" -> terminalOutput.add("/home/user")
            "ls" -> terminalOutput.add(guestFiles.filter { it.substringAfterLast('/') != "user" }.joinToString("  ") { it.substringAfterLast('/') }.ifBlank { "(empty)" })
            "mkdir" -> if (arg.isBlank()) terminalOutput.add("usage: mkdir NAME") else {
                val path = "/home/user/$arg"
                if (path in guestFiles) terminalOutput.add("mkdir: already exists") else { guestFiles.add(path); saveGuestFiles(); terminalOutput.add("created $path") }
            }
            "touch" -> if (arg.isBlank()) terminalOutput.add("usage: touch NAME") else {
                val path = "/home/user/$arg"
                if (path in guestFiles) terminalOutput.add("touch: file already exists") else { guestFiles.add(path); saveGuestFiles(); terminalOutput.add("created $path") }
            }
            "rm" -> {
                val target = "/home/user/$arg"
                if (arg.isBlank()) terminalOutput.add("usage: rm NAME")
                else if (guestFiles.remove(target)) { saveGuestFiles(); terminalOutput.add("removed $target") }
                else terminalOutput.add("rm: no such virtual file")
            }
            "clear" -> terminalOutput.clear()
            "date" -> terminalOutput.add(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()))
            "free" -> terminalOutput.add("Memory: ${ram.toInt()} MB configured • ${ram.toInt() / 3} MB guest estimate available")
            "df" -> terminalOutput.add("Filesystem  Size  Used  Available\n/dev/vdisk  ${disk.toInt()}G  ${guestFiles.size * 2}M  ${disk.toInt()}G")
            else -> terminalOutput.add("command not found: ${parts[0]}. Type help.")
        }
        while (terminalOutput.size > 80) terminalOutput.removeAt(0)
    }
    var booting by remember { mutableStateOf(false) }
    var bootProgress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    fun persist() {
        prefs.edit().putString("name", name).putInt("cpu", cpu.toInt())
            .putInt("ram", ram.toInt()).putInt("disk", disk.toInt())
            .putBoolean("running", running).apply()
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF203B66), Color(0xFF514078)))).padding(18.dp)) {
                    Text("GPTOS VIRTUALIZATION", color = Color.White.copy(alpha = .75f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Virtual Machine Manager", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Configure a guest computer and boot its simulated desktop.", color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
                }
            }
        }
        item { OutlinedTextField(name, { name = it; persist() }, Modifier.fillMaxWidth(), label = { Text("Machine name") }, singleLine = true) }
        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Memory, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Virtual hardware", Modifier.weight(1f).padding(start = 9.dp), fontWeight = FontWeight.Bold)
                    }
                    Text("CPU cores: ${cpu.toInt()}", fontSize = 13.sp)
                    Slider(value = cpu, onValueChange = { cpu = it }, onValueChangeFinished = { persist() }, valueRange = 1f..8f, steps = 6)
                    Text("RAM: ${ram.toInt()} MB", fontSize = 13.sp)
                    Slider(value = ram, onValueChange = { ram = it }, onValueChangeFinished = { persist() }, valueRange = 512f..8192f, steps = 14)
                    Text("Virtual disk: ${disk.toInt()} GB", fontSize = 13.sp)
                    Slider(value = disk, onValueChange = { disk = it }, onValueChangeFinished = { persist() }, valueRange = 8f..128f, steps = 14)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Computer, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Guest system", Modifier.weight(1f).padding(start = 9.dp), fontWeight = FontWeight.Bold)
                        Text(if (running) "RUNNING" else "POWERED OFF", color = if (running) Color(0xFF42C78B) else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("GptOS Guest Linux • Virtual BIOS • ${cpu.toInt()} vCPU • ${ram.toInt()} MB RAM • ${disk.toInt()} GB disk", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(
                        onClick = {
                            if (running) {
                                running = false
                                booting = false
                                bootProgress = 0f
                                guestApp = "Desktop"
                                persist()
                            } else if (!booting) {
                                booting = true
                                bootProgress = 0f
                                scope.launch {
                                    repeat(24) { step ->
                                        delay(85)
                                        bootProgress = (step + 1) / 24f
                                    }
                                    running = true
                                    booting = false
                                    guestApp = "Desktop"
                                    persist()
                                }
                            }
                        },
                        enabled = running || !booting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(if (running) Icons.Filled.PowerSettingsNew else Icons.Filled.PlayArrow, null)
                        Text(when {
                            running -> "Shut down guest"
                            booting -> "Starting guest system…"
                            else -> "Boot virtual machine"
                        })
                    }
                    if (booting) {
                        LinearProgressIndicator(
                            progress = { bootProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Initializing virtual BIOS • Checking guest devices • Starting desktop services • ${(bootProgress * 100).toInt()}%",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (running) {
            item {
                Text("Guest desktop", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Select an app inside the simulated guest OS.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                    guestApps.forEach { app ->
                        Surface(
                            onClick = { guestApp = app },
                            shape = RoundedCornerShape(12.dp),
                            color = if (guestApp == app) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(when (app) {
                                    "Files" -> Icons.Filled.Folder
                                    "Terminal" -> Icons.Filled.Code
                                    "Settings" -> Icons.Filled.Settings
                                    "Browser" -> Icons.Filled.Language
                                    "Notes" -> Icons.Filled.EditNote
                                    else -> Icons.Filled.SportsEsports
                                }, null)
                                Text(app, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(guestApp, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        when (guestApp) {
                            "Terminal" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 250.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF07120F)).padding(12.dp)) {
                                        terminalOutput.forEach { line -> Text(line, color = Color(0xFF8DE0A8), fontSize = 11.sp) }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(terminalInput, { terminalInput = it }, Modifier.weight(1f), singleLine = true, label = { Text("Virtual command") })
                                        Button(onClick = { runGuestCommand(terminalInput); terminalInput = "" }) { Text("Run") }
                                    }
                                }
                            }
                            "Files" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Virtual disk • /home/user", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    guestFiles.forEach { path ->
                                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(if (path.endsWith(".txt")) Icons.Filled.Description else Icons.Filled.Folder, null)
                                            Text(path.substringAfterLast('/'), Modifier.weight(1f).padding(start = 9.dp), fontSize = 13.sp)
                                            TextButton(onClick = { guestFiles.remove(path); saveGuestFiles() }) { Text("Delete") }
                                        }
                                    }
                                    OutlinedButton(onClick = { val path = "/home/user/NewFolder${guestFiles.size}"; guestFiles.add(path); saveGuestFiles() }) { Text("Create folder") }
                                }
                            }
                            "Settings" -> Text("Guest display: Auto\nNetwork: Virtual NAT (isolated simulation)\nSound: Enabled\nGuest services: Running\nConfigured RAM: ${ram.toInt()} MB", fontSize = 12.sp)
                            "Browser" -> Text("Guest Web Browser\nThis guest app is currently an offline placeholder; use the host Browser app for web access.", fontSize = 12.sp)
                            "Notes" -> OutlinedTextField(guestNote, { guestNote = it; prefs.edit().putString("guest_note", it).apply() }, Modifier.fillMaxWidth().height(180.dp), label = { Text("Guest notes (autosaved)") })
                            else -> {
                                var taps by remember { mutableIntStateOf(0) }
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Guest Arcade • Tap the core")
                                    Text(guestArcadeScore.toString(), fontSize = 38.sp, fontWeight = FontWeight.Bold)
                                    Button(onClick = {
                                        guestArcadeScore++
                                        prefs.edit().putInt("guest_arcade_score", guestArcadeScore).apply()
                                    }) { Text("TAP") }
                                    TextButton(onClick = {
                                        guestArcadeScore = 0
                                        prefs.edit().putInt("guest_arcade_score", 0).apply()
                                    }) { Text("Reset") }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("Important", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("GptOS currently simulates a virtual computer inside Android. The CPU, RAM and disk controls describe guest configuration; this build does not yet execute arbitrary ISO images or boot a separate Linux/Windows kernel like VirtualBox.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyScreen(title: String, message: String) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Filled.Inbox, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }
}
