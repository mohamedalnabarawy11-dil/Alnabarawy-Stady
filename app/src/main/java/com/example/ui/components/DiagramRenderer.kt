package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.ai.QuestionDiagram
import com.example.ui.theme.LocalNabraawyColors

@Composable
fun QuestionDiagramCard(
    diagram: QuestionDiagram,
    modifier: Modifier = Modifier
) {
    val palette = LocalNabraawyColors.current
    if (diagram.diagramType == "NONE" || (diagram.labels.isEmpty() && diagram.values.isEmpty() && diagram.title.isBlank())) {
        return
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.elevatedCardBg,
        border = BorderStroke(1.dp, palette.goldBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (diagram.title.isNotBlank()) {
                Text(
                    text = diagram.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = palette.gold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            when (diagram.diagramType) {
                "GEOMETRY_TRIANGLE" -> {
                    val gold = palette.gold
                    val textColor = palette.primaryText
                    Box(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(120.dp).align(Alignment.Center)) {
                            val cx = size.width / 2f
                            val top = Offset(cx, 12f)
                            val left = Offset(cx - size.minDimension * 0.65f, size.height - 14f)
                            val right = Offset(cx + size.minDimension * 0.65f, size.height - 14f)
                            val path = Path().apply {
                                moveTo(top.x, top.y)
                                lineTo(left.x, left.y)
                                lineTo(right.x, right.y)
                                close()
                            }
                            drawPath(path, color = gold.copy(alpha = 0.14f))
                            drawPath(path, color = gold, style = Stroke(width = 4f))
                        }
                        if (diagram.labels.isNotEmpty()) {
                            Text(
                                text = diagram.labels[0],
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = textColor,
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }
                        if (diagram.labels.size > 1) {
                            Text(
                                text = diagram.labels[1],
                                style = MaterialTheme.typography.labelMedium,
                                color = textColor,
                                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp)
                            )
                        }
                        if (diagram.labels.size > 2) {
                            Text(
                                text = diagram.labels[2],
                                style = MaterialTheme.typography.labelMedium,
                                color = textColor,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 20.dp)
                            )
                        }
                    }
                }

                "GEOMETRY_RECT" -> {
                    val gold = palette.gold
                    Box(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(86.dp).align(Alignment.Center)) {
                            val rectW = (size.width * 0.56f).coerceAtLeast(120f)
                            val rectH = size.height * 0.8f
                            val left = (size.width - rectW) / 2f
                            val top = (size.height - rectH) / 2f
                            drawRect(
                                color = gold.copy(alpha = 0.12f),
                                topLeft = Offset(left, top),
                                size = Size(rectW, rectH)
                            )
                            drawRect(
                                color = gold,
                                topLeft = Offset(left, top),
                                size = Size(rectW, rectH),
                                style = Stroke(width = 4f)
                            )
                        }
                        if (diagram.labels.isNotEmpty()) {
                            Text(
                                text = diagram.labels[0],
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.primaryText,
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }
                        if (diagram.labels.size > 1) {
                            Text(
                                text = diagram.labels[1],
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.primaryText,
                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)
                            )
                        }
                    }
                }

                "CHART_BAR" -> {
                    val maxVal = diagram.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
                    Row(
                        modifier = Modifier.fillMaxWidth().height(130.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val count = maxOf(diagram.labels.size, diagram.values.size).coerceAtMost(5)
                        for (i in 0 until count) {
                            val v = diagram.values.getOrElse(i) { 0.0 }
                            val label = diagram.labels.getOrElse(i) { "" }
                            val frac = (v / maxVal).toFloat().coerceIn(0.08f, 1f)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                            ) {
                                Text(
                                    text = if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.1f", v),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.gold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .width(26.dp)
                                        .height((78f * frac).dp)
                                        .background(palette.gold.copy(alpha = 0.85f), RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.primaryText,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }

                "MAP_COMPASS" -> {
                    val n = diagram.labels.getOrElse(0) { "شمال" }
                    val e = diagram.labels.getOrElse(1) { "شرق" }
                    val s = diagram.labels.getOrElse(2) { "جنوب" }
                    val w = diagram.labels.getOrElse(3) { "غرب" }
                    val center = diagram.labels.getOrElse(4) { "" }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DiagramBadge(text = "↑ $n")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DiagramBadge(text = e)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.Explore,
                                    contentDescription = "Map compass",
                                    tint = palette.gold,
                                    modifier = Modifier.size(34.dp)
                                )
                                if (center.isNotBlank()) {
                                    Text(
                                        text = center,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.gold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            DiagramBadge(text = w)
                        }
                        DiagramBadge(text = "↓ $s")
                    }
                }

                else -> { // FLOW_STEPS or LABELED_BOX
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        diagram.labels.take(5).forEachIndexed { idx, lbl ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.cardBg, RoundedCornerShape(10.dp))
                                    .border(1.dp, palette.goldBorder, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}. $lbl",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryText,
                                    textAlign = TextAlign.Center
                                )
                                if (diagram.diagramType == "FLOW_STEPS" && idx < diagram.labels.lastIndex) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = palette.gold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagramBadge(text: String) {
    val palette = LocalNabraawyColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.goldBorder)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.primaryText,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
