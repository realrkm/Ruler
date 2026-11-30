package com.ruler.ar.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ruler.ar.MainActivity

object WidgetLaunchTargets {
    const val EXTRA_KEY = "launch_target"
    const val AR_TAPE = "ar_tape"
    const val ROOM_PLAN = "room_plan"
    const val SCREEN_RULER = "screen_ruler"
    const val PHOTO_RULER = "photo_ruler"
    const val BUBBLE_LEVEL = "bubble_level"
}

private val LaunchKey = ActionParameters.Key<String>(WidgetLaunchTargets.EXTRA_KEY)

class RulerQuickToolsWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            QuickToolsWidgetContent()
        }
    }

    @Composable
    private fun QuickToolsWidgetContent() {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color(0xFF0B1120)))
                .cornerRadius(20.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Text(
                text = "RULER AR • QUICK MEASURE",
                style = TextStyle(
                    color = ColorProvider(Color(0xFFFF6D00)),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = GlanceModifier.height(8.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                WidgetPill("AR Tape", WidgetLaunchTargets.AR_TAPE, Color(0xFFFF6D00), GlanceModifier.defaultWeight())
                WidgetPill("Plan 3D", WidgetLaunchTargets.ROOM_PLAN, Color(0xFF38BDF8), GlanceModifier.defaultWeight())
                WidgetPill("2D Ruler", WidgetLaunchTargets.SCREEN_RULER, Color(0xFF10B981), GlanceModifier.defaultWeight())
                WidgetPill("Photo", WidgetLaunchTargets.PHOTO_RULER, Color(0xFFF59E0B), GlanceModifier.defaultWeight())
            }
        }
    }

    @Composable
    private fun WidgetPill(
        label: String,
        target: String,
        accent: Color,
        modifier: GlanceModifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .padding(horizontal = 3.dp)
                .background(ColorProvider(Color(0xFF162033)))
                .cornerRadius(12.dp)
                .clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(LaunchKey to target)
                    )
                )
                .padding(vertical = 10.dp, horizontal = 4.dp)
        ) {
            Text(
                text = label,
                style = TextStyle(
                    color = ColorProvider(accent),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

class RulerQuickToolsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RulerQuickToolsWidget()
}
