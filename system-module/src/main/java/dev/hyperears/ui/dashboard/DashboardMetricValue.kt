package dev.hyperears.ui.dashboard

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Composable
internal fun DashboardMetricValue(metric: DeviceMetric, style: TextStyle, suffixColor: Color) {
    val valueStyle = style.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    val suffix = metric.valueSuffix
    if (suffix == null) {
        BasicText(text = metric.value, style = valueStyle, maxLines = 1)
        return
    }

    val text = buildAnnotatedString {
        append(metric.value)
        withStyle(SpanStyle(color = suffixColor, fontSize = 0.58.em, fontWeight = FontWeight.Normal)) {
            append(suffix)
        }
    }
    BasicText(
        text = text,
        style = valueStyle,
        softWrap = false,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(
            minFontSize = style.fontSize * 0.65f,
            maxFontSize = style.fontSize,
            stepSize = 0.25.sp,
        ),
    )
}
