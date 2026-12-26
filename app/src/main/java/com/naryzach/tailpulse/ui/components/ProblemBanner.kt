package com.naryzach.tailpulse.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.TextSecondary

/** Why there are no new numbers, and how old the ones on the screen are. Nothing if all is well. */
@Composable
fun ProblemBanner(snapshot: ServerHealthSnapshot?, modifier: Modifier = Modifier) {
    val message = snapshot?.errorMessage ?: return
    val color = if (snapshot.isOnline) AccentYellow else AccentRed
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(text = message, fontSize = 12.sp, lineHeight = 17.sp, color = color)
        snapshot.metricsAt?.let { at ->
            val day = if (DateUtils.isToday(at)) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL
            val time = DateUtils.formatDateTime(LocalContext.current, at, DateUtils.FORMAT_SHOW_TIME or day)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "The numbers below are from $time.", fontSize = 12.sp, lineHeight = 17.sp, color = TextSecondary)
        }
    }
}
