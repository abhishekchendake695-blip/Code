package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.data.local.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

val LaunchRouteParamKey = ActionParameters.Key<String>("launch_route")

class CodePocketWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val summary = withContext(Dispatchers.IO) {
            runCatching {
                val db = AppDatabase.getInstance(context)
                val projects = db.codingProjectDao().observeAll().first()
                val runs = db.pipelineRunDao().observeAll().first()
                val envs = db.serverEnvironmentDao().observeAll().first()
                val topProj = projects.firstOrNull()
                val latestRun = runs.firstOrNull()
                Triple(
                    topProj?.name ?: "CodePocket Workspace",
                    "${envs.size} Server(s) • ${topProj?.progressPercent ?: 0}% Ready",
                    latestRun?.let { "${it.status}: ${it.taskName}" } ?: "Pipeline Idle"
                )
            }.getOrDefault(Triple("CodePocket", "Mobile AI Dev", "Tap to launch"))
        }

        provideContent {
            WidgetContent(
                projectTitle = summary.first,
                serverSummary = summary.second,
                pipelineSummary = summary.third
            )
        }
    }

    @Composable
    private fun WidgetContent(
        projectTitle: String,
        serverSummary: String,
        pipelineSummary: String
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color(0xFF0B1220)))
                .cornerRadius(18.dp)
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "CodePocket • $projectTitle",
                style = TextStyle(
                    color = ColorProvider(Color(0xFF22D3EE)),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = serverSummary,
                style = TextStyle(
                    color = ColorProvider(Color(0xFFE2E8F0)),
                    fontSize = 12.sp
                ),
                maxLines = 1
            )
            Text(
                text = pipelineSummary,
                style = TextStyle(
                    color = ColorProvider(Color(0xFF34D399)),
                    fontSize = 11.sp
                ),
                maxLines = 1
            )
            Spacer(GlanceModifier.height(10.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start
            ) {
                Button(
                    text = "AI Chat",
                    onClick = actionStartActivity<MainActivity>(
                        actionParametersOf(LaunchRouteParamKey to "chat")
                    )
                )
                Spacer(GlanceModifier.width(8.dp))
                Button(
                    text = "Terminal",
                    onClick = actionStartActivity<MainActivity>(
                        actionParametersOf(LaunchRouteParamKey to "terminal")
                    )
                )
            }
        }
    }
}

class CodePocketWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CodePocketWidget()
}
