package com.example.pyatiletka

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import com.example.pyatiletka.widget.SovietTaskWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PyatiletkaApp()
        }
    }
}

@Composable
fun PyatiletkaApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context) }
    val repo = remember { StateRepository(context) }

    val progress by repo.progressFlow.collectAsState(initial = SovietProgressState())
    val activeTasks by db.taskDao().getActiveTasks().collectAsState(initial = emptyList())
    val historyTasks by db.taskDao().getCompletedHistory().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableIntStateOf(0) } // 0: 現行ノルマ, 1: 功績履歴
    var selectedTagFilter by remember { mutableStateOf("") }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var stalinPraiseMessage by remember { mutableStateOf<String?>(null) }

    // 起動中10秒ごとに期限切れチェック（3回でシベリア送致）
    LaunchedEffect(activeTasks) {
        while (true) {
            val now = System.currentTimeMillis()
            activeTasks.filter { !it.isFailedCounted && it.deadlineEpochMillis != null && it.deadlineEpochMillis < now }
                .forEach { overdue ->
                    db.taskDao().updateTask(overdue.copy(isFailedCounted = true))
                    repo.registerStrikeAndCheckGameOver()
                    SovietTaskWidget().updateAll(context)
                }
            delay(10_000L)
        }
    }

    // HTML版（ソビエト構成主義ポスター配色）
    val sovietRed = Color(0xFFC8102E)
    val darkRed = Color(0xFF7A091B)
    val sovietGold = Color(0xFFFFD700)
    val posterPaper = Color(0xFFF2EAD3) // 羊皮紙・プロパガンダポスター風の背景色
    val inkBlack = Color(0xFF1A1614)
    val darkBg = Color(0xFF141110)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = darkBg,
        topBar = {
            // ステータスバー領域の余白（statusBarsPadding）を明示的に確保
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(sovietRed)
                    .statusBarsPadding()
                    .border(BorderStroke(2.dp, sovietGold), RectangleShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "★ ПЯТИЛЕТКА（五ヶ年計画）",
                            color = sovietGold,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "ПРОЛЕТАРИИ ВСЕХ СТРАН, СОЕДИНЯЙТЕСЬ!",
                            color = posterPaper,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { showGoalDialog = true },
                        shape = RectangleShape,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = darkRed,
                            contentColor = sovietGold
                        ),
                        border = BorderStroke(1.5.dp, sovietGold),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("目標: ${progress.targetPoints}PT ✎", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(6.dp))

                // 粛清警告インジケーター（HTML版の警告バー再現）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(inkBlack.copy(alpha = 0.85f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "НКВД 粛清警告（3回不達でシベリア送致）:",
                        color = posterPaper,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "☠ ".repeat(progress.strikeCount) + "○ ".repeat(3 - progress.strikeCount) + "(${progress.strikeCount}/3)",
                        color = if (progress.strikeCount > 0) Color(0xFFFF5252) else sovietGold,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // --- ピクセルアート発展キャンバス ＋ 工業化プログレスバー ---
            SovietIndustrialCanvas(progress = progress)

            // --- コントロールバー（タブ切り替え ＋ 新規指令発令ボタン） ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF241E1C))
                    .border(BorderStroke(1.dp, Color(0xFF4A3F3B)), RectangleShape)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PropagandaTabButton("現行ノルマ (${activeTasks.size})", selectedTab == 0) { selectedTab = 0 }
                Spacer(Modifier.width(6.dp))
                PropagandaTabButton("功績履歴 (${historyTasks.size})", selectedTab == 1) { selectedTab = 1 }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        editingTask = null
                        showTaskDialog = true
                    },
                    shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = sovietRed),
                    border = BorderStroke(1.dp, sovietGold),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("＋ 新規指令発令", color = sovietGold, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }

            // --- タグ絞り込みバー ---
            val allTags = activeTasks.map { it.tag }.filter { it.isNotBlank() }.distinct()
            if (selectedTab == 0 && allTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1B1715))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("部門タグ: ", color = Color(0xFFA0988A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "[全部門]",
                        color = if (selectedTagFilter.isEmpty()) sovietGold else posterPaper,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { selectedTagFilter = "" }.padding(end = 8.dp)
                    )
                    allTags.forEach { t ->
                        Text(
                            text = "#$t",
                            color = if (selectedTagFilter == t) sovietGold else posterPaper,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { selectedTagFilter = t }.padding(end = 8.dp)
                        )
                    }
                }
            }

            // --- タスク / 履歴リスト ---
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF181412))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedTab == 0) {
                    val filtered = if (selectedTagFilter.isEmpty()) activeTasks else activeTasks.filter { it.tag == selectedTagFilter }
                    if (filtered.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp)
                                    .border(1.dp, Color(0xFF4A3F3B), RectangleShape)
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "現在発令中の労働ノルマはありません。\n「＋ 新規指令発令」から計画を追加せよ！",
                                    color = Color(0xFFA0988A),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { task ->
                            PropagandaTaskCard(
                                task = task,
                                onComplete = {
                                    scope.launch {
                                        TaskActionProcessor.completeTask(context, task.id)
                                        SovietTaskWidget().updateAll(context)
                                        stalinPraiseMessage = "「Молодец, товарищ!（よくやった、同志！）\n『${task.title}』の完遂により +${task.points}PT の工業化が前進した！」"
                                    }
                                },
                                onEdit = {
                                    editingTask = task
                                    showTaskDialog = true
                                },
                                onDelete = {
                                    scope.launch {
                                        db.taskDao().deleteTask(task)
                                        SovietTaskWidget().updateAll(context)
                                    }
                                }
                            )
                        }
                    }
                } else {
                    items(historyTasks, key = { it.id }) { hist ->
                        HistoryCard(hist)
                    }
                }
            }
        }
    }

    // --- 総合達成ポイント（最終目標）変更ダイアログ ---
    if (showGoalDialog) {
        var inputText by remember { mutableStateOf(progress.targetPoints.toString()) }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("総合達成ポイント（最終目標）設定") },
            text = {
                Column {
                    Text("最終目標ポイントを変更すると、5段階の発展しきい値が自動的に再計算されます。", fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it.filter { c -> c.isDigit() } },
                        label = { Text("目標ポイント (例: 1000, 3000)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newVal = inputText.toIntOrNull() ?: 1000
                    scope.launch {
                        repo.updateTargetPoints(newVal)
                        SovietTaskWidget().updateAll(context)
                    }
                    showGoalDialog = false
                }) { Text("決定") }
            },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }) { Text("キャンセル") } }
        )
    }

    // --- タスク追加・編集ダイアログ（前回のスクロール＋日時ピッカー対応版をそのまま利用） ---
    if (showTaskDialog) {
        TaskEditDialog(
            initialTask = editingTask,
            onDismiss = { showTaskDialog = false },
            onSave = { savedTask ->
                scope.launch {
                    if (savedTask.id == 0L) db.taskDao().insertTask(savedTask)
                    else db.taskDao().updateTask(savedTask)
                    SovietTaskWidget().updateAll(context)
                }
                showTaskDialog = false
            }
        )
    }

    // --- スターリン称賛カットイン演出 ---
    stalinPraiseMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { stalinPraiseMessage = null },
            shape = RectangleShape,
            containerColor = Color(0xFF8B0000),
            title = { Text("★ СТАЛИН ОДОБРЯЕТ（書記長の称賛）", color = sovietGold, fontWeight = FontWeight.Black) },
            text = { Text(msg, color = Color.White, fontSize = 15.sp) },
            confirmButton = {
                Button(
                    onClick = { stalinPraiseMessage = null },
                    shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = sovietGold)
                ) { Text("Слава СССР!（ソ連に栄光あれ！）", color = Color.Black, fontWeight = FontWeight.Bold) }
            }
        )
    }

    // --- シベリア送致（粛清）ゲームオーバー演出 ---
    if (progress.isGameOver) {
        AlertDialog(
            onDismissRequest = {},
            shape = RectangleShape,
            containerColor = Color.Black,
            title = { Text("☠ В СИБИРЬ!（シベリア送致・粛清）", color = sovietRed, fontWeight = FontWeight.Black) },
            text = {
                Text(
                    "期限不達が3回に達したため、スターリン書記長の指令によりシベリア送致となりました。\n\n" +
                            "・工業ポイントと発展段階はリセットされました。\n" +
                            "・過去に達成した功績履歴はアーカイブに保持されています。",
                    color = posterPaper
                )
            },
            confirmButton = {
                Button(
                    onClick = { scope.launch { repo.clearGameOverFlag() } },
                    shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = sovietRed)
                ) { Text("強制労働から再起する", color = Color.White) }
            }
        )
    }
}

// --- ピクセルアート発展キャンバス ＋ HTML版風プログレスゲージ ---
@Composable
fun SovietIndustrialCanvas(progress: SovietProgressState) {
    val stageNames = listOf(
        "STAGE 1: 農村・ネップ期 [КОЛХОЗ]",
        "STAGE 2: 初期重工業化 [СТАЛЬ]",
        "STAGE 3: スターリン建築都市 [МОСКВА]",
        "STAGE 4: 巨大コンビナート網 [ЭНЕРГИЯ]",
        "STAGE 5: 宇宙開発時代 [КОСМОС]"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E1A18))
            .border(BorderStroke(1.5.dp, Color(0xFF5A4E48)), RectangleShape)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
            val w = size.width
            val h = size.height
            val groundY = h * 0.80f

            val skyColor = when (progress.stage) {
                1 -> Color(0xFF87CEEB)
                2 -> Color(0xFFD98A4E)
                3 -> Color(0xFF4A5D75)
                4 -> Color(0xFF232B3E)
                else -> Color(0xFF0B0E1A)
            }
            drawRect(skyColor, size = Size(w, groundY))
            drawRect(
                if (progress.stage == 1) Color(0xFF4E7A34) else Color(0xFF3A3532),
                topLeft = Offset(0f, groundY),
                size = Size(w, h - groundY)
            )

            when (progress.stage) {
                1 -> drawStage1Farm(w, groundY, progress.subLevel)
                2 -> drawStage2Factory(w, groundY, progress.subLevel)
                3 -> drawStage3StalinCity(w, groundY, progress.subLevel)
                4 -> drawStage4Kombinat(w, groundY, progress.subLevel)
                5 -> drawStage5Space(w, groundY, progress.subLevel)
            }
        }

        // 工業化達成率プログレスバー（HTML版の赤×金ゲージ）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(Color(0xFF120F0E))
                .border(BorderStroke(1.dp, Color(0xFFFFD700)), RectangleShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.progressRatio)
                    .background(Color(0xFFC8102E))
            )
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${stageNames[progress.stage - 1]} (Lv.${progress.subLevel}/4)",
                    color = Color(0xFFFFD700),
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${progress.currentPoints} / ${progress.targetPoints} PT (${(progress.progressRatio * 100).toInt()}%)",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
        }
    }
}

// --- HTML版（ソビエトポスター・角張ったカードデザイン）のタスクカード ---
@Composable
fun PropagandaTaskCard(task: TaskEntity, onComplete: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val formatter = remember { DateTimeFormatter.ofPattern("MM/dd HH:mm") }
    val deadlineStr = task.deadlineEpochMillis?.let {
        LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()).format(formatter)
    } ?: "無期限"

    val quadrantColor = Color(task.quadrant.colorHex)
    val posterPaper = Color(0xFFF2EAD3)
    val inkBlack = Color(0xFF1A1614)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(posterPaper)
            .border(BorderStroke(2.dp, inkBlack), RectangleShape)
    ) {
        // 左端の象限カラー帯
        Box(
            modifier = Modifier
                .width(8.dp)
                .height(104.dp)
                .background(quadrantColor)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            // 象限バッジ ＋ ポイント ＋ タグ
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(quadrantColor)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${task.quadrant.label} +${task.points}PT",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                if (task.tag.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "#${task.tag}",
                        color = Color(0xFF1E56A0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // タスクタイトル
            Text(
                text = task.title,
                color = inkBlack,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // メモ
            if (task.description.isNotBlank()) {
                Text(
                    text = task.description,
                    color = Color(0xFF4A423D),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))

            // 期限・周期 ＋ 編集/削除リンク
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "期限: $deadlineStr | ${task.repeatType.label}",
                    color = if (task.isFailedCounted) Color(0xFFC8102E) else Color(0xFF5A504A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "[編集]",
                    color = Color(0xFF1E56A0),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onEdit() }.padding(horizontal = 6.dp)
                )
                Text(
                    text = "[破棄]",
                    color = Color(0xFFC8102E),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onDelete() }
                )
            }
        }

        // 右側の完了スタンプ風ボタン
        Box(
            modifier = Modifier
                .width(74.dp)
                .height(104.dp)
                .background(Color(0xFFC8102E))
                .clickable { onComplete() }
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("★", color = Color(0xFFFFD700), fontSize = 18.sp, fontWeight = FontWeight.Black)
                Text("達成", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
fun PropagandaTabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(if (selected) Color(0xFFFFD700) else Color(0xFF3A322E))
            .border(BorderStroke(1.dp, if (selected) Color.Black else Color(0xFF6E625C)), RectangleShape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else Color(0xFFF2EAD3),
            fontWeight = FontWeight.Black,
            fontSize = 12.sp
        )
    }
}

@Composable
fun HistoryCard(task: TaskEntity) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF26211E))
            .border(BorderStroke(1.dp, Color(0xFFFFD700)), RectangleShape)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🎖️ ", fontSize = 18.sp)
        Column(modifier = Modifier.weight(1f)) {
            Text(task.title, color = Color(0xFFF2EAD3), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("獲得功績: +${task.points}PT (${task.quadrant.label})", color = Color(0xFFFFD700), fontSize = 11.sp)
        }
    }
}
private fun DrawScope.drawStage1Farm(w: Float, groundY: Float, subLevel: Int) {
    // subLevelに応じて木造小屋（イズバ）が1棟〜4棟に増える
    for (i in 0 until subLevel) {
        val x = w * (0.15f + i * 0.18f)
        drawRect(Color(0xFF8B5A2B), topLeft = Offset(x, groundY - 35f), size = Size(45f, 35f))
        drawRect(Color(0xFFC8102E), topLeft = Offset(x - 4f, groundY - 47f), size = Size(53f, 12f))
    }
    if (subLevel >= 3) {
        // 赤いトラクター登場
        drawRect(Color(0xFFC8102E), topLeft = Offset(w * 0.78f, groundY - 22f), size = Size(34f, 16f))
        drawCircle(Color.Black, radius = 8f, center = Offset(w * 0.79f, groundY - 6f))
        drawCircle(Color.Black, radius = 6f, center = Offset(w * 0.85f, groundY - 4f))
    }
}

private fun DrawScope.drawStage2Factory(w: Float, groundY: Float, subLevel: Int) {
    // 工場棟と煙突がsubLevelに応じて増設
    drawRect(Color(0xFF5A524C), topLeft = Offset(w * 0.1f, groundY - 55f), size = Size(w * 0.5f, 55f))
    for (i in 0 until subLevel) {
        val cx = w * (0.15f + i * 0.12f)
        drawRect(Color(0xFF7A2E22), topLeft = Offset(cx, groundY - 95f - i * 8f), size = Size(16f, 40f + i * 8f))
        // 煙
        drawCircle(Color(0x88CCCCCC), radius = 12f + i * 2f, center = Offset(cx + 12f, groundY - 110f - i * 8f))
    }
    // 貨物列車
    for (c in 0 until subLevel) {
        drawRect(Color(0xFF222222), topLeft = Offset(w * (0.62f + c * 0.08f), groundY - 18f), size = Size(24f, 14f))
    }
}

private fun DrawScope.drawStage3StalinCity(w: Float, groundY: Float, subLevel: Int) {
    // スターリン様式高層建築がsubLevelごとに階層高く建設される
    val towerHeight = 50f + subLevel * 22f
    drawRect(Color(0xFFD6CBB5), topLeft = Offset(w * 0.35f, groundY - towerHeight), size = Size(w * 0.3f, towerHeight))
    drawRect(Color(0xFFC8102E), topLeft = Offset(w * 0.48f, groundY - towerHeight - 25f), size = Size(12f, 25f))
    // 周辺の集合住宅（フルシチョフカ前身）
    for (i in 0 until subLevel) {
        drawRect(Color(0xFF8C8275), topLeft = Offset(w * (0.06f + i * 0.07f), groundY - 45f), size = Size(22f, 45f))
    }
}

private fun DrawScope.drawStage4Kombinat(w: Float, groundY: Float, subLevel: Int) {
    // 巨大コンビナート＆冷却塔・高圧鉄塔
    for (i in 0 until subLevel) {
        val x = w * (0.1f + i * 0.21f)
        drawRect(Color(0xFF4B5563), topLeft = Offset(x, groundY - 75f), size = Size(55f, 75f))
        // 窓の灯り
        drawRect(Color(0xFFFFD700), topLeft = Offset(x + 10f, groundY - 60f), size = Size(35f, 8f))
        drawRect(Color(0xFFFFD700), topLeft = Offset(x + 10f, groundY - 40f), size = Size(35f, 8f))
    }
}

private fun DrawScope.drawStage5Space(w: Float, groundY: Float, subLevel: Int) {
    // 星空＆スプートニク衛星
    for (s in 0 until subLevel * 3) {
        drawCircle(Color.White, radius = 2f, center = Offset(w * ((s * 0.17f) % 0.95f), 15f + (s * 13f) % 60f))
    }
    // バイコヌール発射台とソユーズロケット
    drawRect(Color(0xFF6B7280), topLeft = Offset(w * 0.42f, groundY - 90f), size = Size(14f, 90f))
    val rocketY = if (subLevel == 4) groundY - 135f else groundY - 95f
    drawRect(Color.White, topLeft = Offset(w * 0.48f, rocketY), size = Size(18f, 75f))
    drawRect(Color(0xFFC8102E), topLeft = Offset(w * 0.48f, rocketY - 14f), size = Size(18f, 14f))
    if (subLevel == 4) {
        // 打ち上げ噴射炎
        drawCircle(Color(0xFFFF6600), radius = 18f, center = Offset(w * 0.49f + 9f, rocketY + 85f))
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditDialog(initialTask: TaskEntity?, onDismiss: () -> Unit, onSave: (TaskEntity) -> Unit) {
    var title by remember { mutableStateOf(initialTask?.title ?: "") }
    var desc by remember { mutableStateOf(initialTask?.description ?: "") }
    var tag by remember { mutableStateOf(initialTask?.tag ?: "") }
    var quadrant by remember { mutableStateOf(initialTask?.quadrant ?: TaskQuadrant.Q2_IMPORTANT_NOT_URGENT) }
    var repeatType by remember { mutableStateOf(initialTask?.repeatType ?: RepeatType.NONE) }
    var intervalStr by remember { mutableStateOf((initialTask?.repeatInterval ?: 1).toString()) }

    // 期限の日時保持（初期値：編集時は既存期限、新規時はnull=無期限）
    var selectedDateTime by remember {
        mutableStateOf(
            initialTask?.deadlineEpochMillis?.let {
                LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault())
            }
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm") }
    val scrollState = rememberScrollState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTask == null) "新規労働指令の発令" else "指令内容の修正") },
        text = {
            // verticalScroll を付けることで、項目が増えてもラジオボタンが重ならずスクロールできる
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("タスク名（必須）") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("詳細説明メモ") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("タグ（例: 数学, 開発）") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("重要度・緊急性4分類:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                TaskQuadrant.entries.forEach { q ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { quadrant = q }
                            .padding(vertical = 2.dp)
                    ) {
                        RadioButton(selected = quadrant == q, onClick = { quadrant = q })
                        Text("${q.label} (+${q.defaultPoints}PT)", fontSize = 13.sp)
                    }
                }

                // --- 期限（日付・時刻指定） ---
                Text("期限（日時指定）:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    text = selectedDateTime?.format(dateFormatter) ?: "無期限",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { showDatePicker = true }) {
                        Text("日付選択", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = {
                        if (selectedDateTime == null) {
                            selectedDateTime = LocalDateTime.now().plusDays(1).withHour(23).withMinute(59)
                        }
                        showTimePicker = true
                    }) {
                        Text("時刻選択", fontSize = 12.sp)
                    }
                    if (selectedDateTime != null) {
                        TextButton(onClick = { selectedDateTime = null }) {
                            Text("解除", fontSize = 12.sp)
                        }
                    }
                }

                // --- 繰り返し周期 ---
                Text("繰り返し周期:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                RepeatType.entries.forEach { r ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { repeatType = r }
                            .padding(vertical = 2.dp)
                    ) {
                        RadioButton(selected = repeatType == r, onClick = { repeatType = r })
                        Text(r.label, fontSize = 13.sp)
                    }
                }

                if (repeatType == RepeatType.EVERY_N_DAYS || repeatType == RepeatType.EVERY_N_MONTHS) {
                    OutlinedTextField(
                        value = intervalStr,
                        onValueChange = { intervalStr = it.filter { c -> c.isDigit() } },
                        label = {
                            Text(if (repeatType == RepeatType.EVERY_N_DAYS) "何日おきか（数字）" else "何ヶ月おきか（数字）")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val deadlineMillis = selectedDateTime
                        ?.atZone(ZoneId.systemDefault())
                        ?.toInstant()
                        ?.toEpochMilli()

                    val effectiveDate = selectedDateTime ?: LocalDateTime.now()

                    onSave(
                        (initialTask ?: TaskEntity(title = title)).copy(
                            title = title.trim(),
                            description = desc.trim(),
                            tag = tag.trim(),
                            quadrant = quadrant,
                            points = quadrant.defaultPoints,
                            deadlineEpochMillis = deadlineMillis,
                            repeatType = repeatType,
                            repeatInterval = (intervalStr.toIntOrNull() ?: 1).coerceAtLeast(1),
                            repeatDayOfWeek = effectiveDate.dayOfWeek.value,
                            repeatDayOfMonth = effectiveDate.dayOfMonth
                        )
                    )
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } }
    )

    // --- カレンダー日付選択ダイアログ ---
    if (showDatePicker) {
        val initialMillis = (selectedDateTime ?: LocalDateTime.now().plusDays(1))
            .atZone(ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { utcMillis ->
                        val pickedDate = Instant.ofEpochMilli(utcMillis)
                            .atZone(ZoneId.of("UTC"))
                            .toLocalDate()
                        val currentTime = selectedDateTime?.toLocalTime() ?: java.time.LocalTime.of(23, 59)
                        selectedDateTime = LocalDateTime.of(pickedDate, currentTime)
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("キャンセル") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // --- 時計時刻選択ダイアログ ---
    if (showTimePicker) {
        val baseTime = selectedDateTime ?: LocalDateTime.now().plusDays(1).withHour(23).withMinute(59)
        val timePickerState = rememberTimePickerState(
            initialHour = baseTime.hour,
            initialMinute = baseTime.minute,
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("期限時刻の指定") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(onClick = {
                    val baseDate = (selectedDateTime ?: LocalDateTime.now().plusDays(1)).toLocalDate()
                    selectedDateTime = LocalDateTime.of(
                        baseDate,
                        java.time.LocalTime.of(timePickerState.hour, timePickerState.minute)
                    )
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("キャンセル") }
            }
        )
    }
}