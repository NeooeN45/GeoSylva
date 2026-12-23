package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.model.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import com.forestry.counter.R

@Composable
fun IbpLevelBadge(level: IbpLevel, color: Color, modifier: Modifier = Modifier) {
    Surface(color = color, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Text(
            ibpLevelLabel(level),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ibpLevelLabel(level: IbpLevel): String = when (level) {
    IbpLevel.VERY_LOW  -> stringResource(R.string.ibp_level_very_low)
    IbpLevel.LOW       -> stringResource(R.string.ibp_level_low)
    IbpLevel.MEDIUM    -> stringResource(R.string.ibp_level_medium)
    IbpLevel.GOOD      -> stringResource(R.string.ibp_level_good)
    IbpLevel.VERY_GOOD -> stringResource(R.string.ibp_level_very_good)
}

fun ibpLevelColor(level: IbpLevel): Color = when (level) {
    IbpLevel.VERY_LOW  -> Color(0xFFC62828)
    IbpLevel.LOW       -> Color(0xFFE65100)
    IbpLevel.MEDIUM    -> Color(0xFFF9A825)
    IbpLevel.GOOD      -> Color(0xFF2E7D32)
    IbpLevel.VERY_GOOD -> Color(0xFF1565C0)
}
@Composable
fun IbpRadarChart(
    answers: IbpAnswers,
    color: Color,
    modifier: Modifier = Modifier
) {
    val criteria = IbpCriterionId.ALL
    val n = criteria.size
    val values = criteria.map { id -> answers.get(id).coerceAtLeast(0).toFloat() / 5f }

    val gridColor = color.copy(alpha = 0.15f)
    val fillColor = color.copy(alpha = 0.25f)
    val strokeColor = color

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = minOf(cx, cy) * 0.72f
        val angleStep = (2 * Math.PI / n).toFloat()
        val startAngle = (-Math.PI / 2).toFloat()

        fun axisPoint(index: Int, r: Float): Offset {
            val angle = startAngle + index * angleStep
            return Offset(cx + r * kotlin.math.cos(angle), cy + r * kotlin.math.sin(angle))
        }

        listOf(0.4f, 1.0f).forEach { fraction ->
            val gridPath = Path()
            for (i in 0 until n) {
                val pt = axisPoint(i, radius * fraction)
                if (i == 0) gridPath.moveTo(pt.x, pt.y) else gridPath.lineTo(pt.x, pt.y)
            }
            gridPath.close()
            drawPath(gridPath, color = gridColor, style = Stroke(width = 1.dp.toPx()))
        }

        for (i in 0 until n) {
            val outer = axisPoint(i, radius)
            drawLine(color = gridColor, start = Offset(cx, cy), end = outer, strokeWidth = 1.dp.toPx())
        }

        val dataPath = Path()
        for (i in 0 until n) {
            val pt = axisPoint(i, radius * values[i])
            if (i == 0) dataPath.moveTo(pt.x, pt.y) else dataPath.lineTo(pt.x, pt.y)
        }
        dataPath.close()
        drawPath(dataPath, color = fillColor)
        drawPath(dataPath, color = strokeColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

        for (i in 0 until n) {
            val pt = axisPoint(i, radius * values[i])
            drawCircle(color = strokeColor, radius = 4.dp.toPx(), center = pt)
        }
    }
}
