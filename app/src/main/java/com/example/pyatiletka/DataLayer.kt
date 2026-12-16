package com.example.pyatiletka

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

// --- 1. アイゼンハワー・マトリクス4分類 ---
enum class TaskQuadrant(val label: String, val ruLabel: String, val defaultPoints: Int, val colorHex: Long) {
    Q1_URGENT_IMPORTANT("重要 ＆ 緊急", "СРОЧНО И ВАЖНО", 50, 0xFFC8102E),
    Q2_IMPORTANT_NOT_URGENT("重要（長期計画）", "ПЯТИЛЕТКА", 35, 0xFFD4AF37),
    Q3_URGENT_NOT_IMPORTANT("緊急（突発指令）", "ПРИКАЗ", 20, 0xFF1E56A0),
    Q4_NEITHER("日常奉仕作業", "ТРУД", 10, 0xFF555555)
}

// --- 2. 繰り返し設定 ---
enum class RepeatType(val label: String) {
    NONE("単発"),
    DAILY("毎日"),
    WEEKLY("毎週（曜日指定）"),
    MONTHLY("毎月（日付指定）"),
    EVERY_N_DAYS("N日おき"),
    EVERY_N_MONTHS("Nヶ月おき")
}

// --- 3. Room エンティティ（タスク＆履歴） ---
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val quadrant: TaskQuadrant = TaskQuadrant.Q2_IMPORTANT_NOT_URGENT,
    val points: Int = 35,
    val tag: String = "",
    val deadlineEpochMillis: Long? = null, // nullなら期限なし
    val repeatType: RepeatType = RepeatType.NONE,
    val repeatInterval: Int = 1,           // N日おき / Nヶ月おき用
    val repeatDayOfWeek: Int? = null,      // 1(月)〜7(日)
    val repeatDayOfMonth: Int? = null,     // 1〜31
    val isCompleted: Boolean = false,
    val completedAtEpochMillis: Long? = null,
    val isFailedCounted: Boolean = false   // 期限切れカウント済みフラグ
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE isCompleted = 0 ORDER BY deadlineEpochMillis IS NULL, deadlineEpochMillis ASC, id DESC")
    fun getActiveTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 ORDER BY id DESC LIMIT 5")
    suspend fun getActiveTasksSync(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 1 ORDER BY completedAtEpochMillis DESC")
    fun getCompletedHistory(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getTaskById(id: Long): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Delete
    suspend fun deleteTask(task: TaskEntity)
}

@Database(entities = [TaskEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "pyatiletka_db")
                    .build().also { INSTANCE = it }
            }
        }
    }
}

// --- 4. DataStore（目標ポイント・獲得ポイント・粛清警告数） ---
val Context.dataStore by preferencesDataStore(name = "soviet_state")

data class SovietProgressState(
    val currentPoints: Int = 0,
    val targetPoints: Int = 1000, // ユーザーが自由に変更可能
    val strikeCount: Int = 0,     // 3でシベリア送致ゲームオーバー
    val isGameOver: Boolean = false
) {
    // 全体の進捗率 (0.0f 〜 1.0f)
    val progressRatio: Float
        get() = if (targetPoints <= 0) 1f else (currentPoints.toFloat() / targetPoints).coerceIn(0f, 1f)

    // 5段階の時代ステージ (1〜5)
    val stage: Int
        get() = ((progressRatio * 5f).toInt() + 1).coerceIn(1, 5)

    // 各ステージ内の細分化発展レベル (1〜4: 家・工場・高層ビル・ロケットの増設段階)
    val subLevel: Int
        get() {
            val stageSpan = 1f / 5f
            val stageStart = (stage - 1) * stageSpan
            val localRatio = ((progressRatio - stageStart) / stageSpan).coerceIn(0f, 0.999f)
            return ((localRatio * 4f).toInt() + 1).coerceIn(1, 4)
        }
}

class StateRepository(private val context: Context) {
    private val KEY_CURRENT_PT = intPreferencesKey("current_points")
    private val KEY_TARGET_PT = intPreferencesKey("target_points")
    private val KEY_STRIKES = intPreferencesKey("strike_count")
    private val KEY_GAMEOVER = booleanPreferencesKey("is_gameover")

    val progressFlow: Flow<SovietProgressState> = context.dataStore.data.map { prefs ->
        SovietProgressState(
            currentPoints = prefs[KEY_CURRENT_PT] ?: 0,
            targetPoints = prefs[KEY_TARGET_PT] ?: 1000,
            strikeCount = prefs[KEY_STRIKES] ?: 0,
            isGameOver = prefs[KEY_GAMEOVER] ?: false
        )
    }

    suspend fun addPoints(pts: Int) {
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_CURRENT_PT] ?: 0
            prefs[KEY_CURRENT_PT] = cur + pts
        }
    }

    suspend fun updateTargetPoints(newTarget: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_TARGET_PT] = newTarget.coerceAtLeast(50)
        }
    }

    suspend fun registerStrikeAndCheckGameOver(): Boolean {
        var triggeredGameOver = false
        context.dataStore.edit { prefs ->
            val strikes = (prefs[KEY_STRIKES] ?: 0) + 1
            if (strikes >= 3) {
                // 3回失敗でシベリア送致（ポイント・段階リセット、ただしDBの完了履歴は消さない）
                prefs[KEY_STRIKES] = 0
                prefs[KEY_CURRENT_PT] = 0
                prefs[KEY_GAMEOVER] = true
                triggeredGameOver = true
            } else {
                prefs[KEY_STRIKES] = strikes
            }
        }
        return triggeredGameOver
    }

    suspend fun clearGameOverFlag() {
        context.dataStore.edit { prefs -> prefs[KEY_GAMEOVER] = false }
    }
}

// --- 5. タスク完了・次回繰り返し生成の共通ロジック（アプリ本体＆ウィジェット共用） ---
object TaskActionProcessor {
    suspend fun completeTask(context: Context, taskId: Long) {
        val db = AppDatabase.getDatabase(context)
        val repo = StateRepository(context)
        val task = db.taskDao().getTaskById(taskId) ?: return
        if (task.isCompleted) return

        val now = System.currentTimeMillis()
        // 1. 完了状態にして履歴へ保存
        db.taskDao().updateTask(task.copy(isCompleted = true, completedAtEpochMillis = now))
        // 2. 工業ポイント加算
        repo.addPoints(task.points)

        // 3. 繰り返し設定がある場合は次回タスクを自動生成
        if (task.repeatType != RepeatType.NONE) {
            val nextDeadline = calculateNextDeadline(task)
            db.taskDao().insertTask(
                task.copy(
                    id = 0,
                    deadlineEpochMillis = nextDeadline,
                    isCompleted = false,
                    completedAtEpochMillis = null,
                    isFailedCounted = false
                )
            )
        }
    }

    private fun calculateNextDeadline(task: TaskEntity): Long? {
        val baseMillis = task.deadlineEpochMillis ?: System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        var dt = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(baseMillis), zone)

        dt = when (task.repeatType) {
            RepeatType.DAILY -> dt.plusDays(1)
            RepeatType.EVERY_N_DAYS -> dt.plusDays(task.repeatInterval.coerceAtLeast(1).toLong())
            RepeatType.WEEKLY -> {
                val targetDow = DayOfWeek.of((task.repeatDayOfWeek ?: 1).coerceIn(1, 7))
                var candidate = dt.plusDays(1)
                while (candidate.dayOfWeek != targetDow) {
                    candidate = candidate.plusDays(1)
                }
                candidate
            }
            RepeatType.MONTHLY -> {
                val nextMonth = dt.plusMonths(1)
                val day = (task.repeatDayOfMonth ?: dt.dayOfMonth).coerceIn(1, nextMonth.toLocalDate().lengthOfMonth())
                nextMonth.withDayOfMonth(day)
            }
            RepeatType.EVERY_N_MONTHS -> dt.plusMonths(task.repeatInterval.coerceAtLeast(1).toLong())
            RepeatType.NONE -> return null
        }
        return dt.atZone(zone).toInstant().toEpochMilli()
    }
}