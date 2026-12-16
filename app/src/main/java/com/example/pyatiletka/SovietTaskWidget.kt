package com.example.pyatiletka.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.pyatiletka.*
import kotlinx.coroutines.flow.first

val TaskIdParamKey = ActionParameters.Key<Long>("task_id")

class SovietTaskWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getDatabase(context)
        val repo = StateRepository(context)
        val tasks = db.taskDao().getActiveTasksSync()
        val progress = repo.progressFlow.first()

        provideContent {
            WidgetContent(tasks = tasks, progress = progress)
        }
    }

    @Composable
    private fun WidgetContent(tasks: List<TaskEntity>, progress: SovietProgressState) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color(0xFF1A1614)))
                .padding(10.dp)
        ) {
            // ヘッダー（ロシア語タイトル＋進捗）
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "★ ПЯТИЛЕТКА [Stage ${progress.stage}-${progress.subLevel}]",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFFFD700)),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    ),
                    modifier = GlanceModifier.defaultWeight()
                )
                Text(
                    text = "${progress.currentPoints}/${progress.targetPoints}PT",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFE6DEC8)),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                )
            }

            if (tasks.isEmpty()) {
                Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "全ノルマ達成済み！同志よ！",
                        style = TextStyle(color = ColorProvider(Color(0xFFE6DEC8)), fontSize = 12.sp)
                    )
                }
            } else {
                tasks.forEach { task ->
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .background(ColorProvider(Color(0xFF2B2420)))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = task.title,
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFFF5EFE0)),
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            )
                            Text(
                                text = "+${task.points}PT | ${task.quadrant.ruLabel}",
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFFFFD700)),
                                    fontSize = 10.sp
                                )
                            )
                        }

                        // ワンタップ完了ボタン
                        Button(
                            text = "✓ 達成",
                            onClick = actionRunCallback<CompleteTaskActionCallback>(
                                parameters = actionParametersOf(TaskIdParamKey to task.id)
                            ),
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = ColorProvider(Color(0xFFC8102E)),
                                contentColor = ColorProvider(Color.White)
                            )
                        )
                    }
                }
            }
        }
    }
}

class CompleteTaskActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[TaskIdParamKey] ?: return
        TaskActionProcessor.completeTask(context, taskId)
        SovietTaskWidget().updateAll(context)
    }
}

class SovietTaskWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SovietTaskWidget()
}