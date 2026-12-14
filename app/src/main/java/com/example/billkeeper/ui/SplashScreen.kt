package com.example.billkeeper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinish: () -> Unit) {
    var remainingSeconds by rememberSaveable { mutableIntStateOf(3) }

    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            delay(1_000L)
            remainingSeconds--
        }
        onFinish()
    }

    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(colors.surfaceContainerLow)) {
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = "广播位招租",
                style = MaterialTheme.typography.displayMedium.copy(
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 48.sp)
            )
        }

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f)
                .clickable(role = Role.Button, onClick = onFinish),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "跳过 ${remainingSeconds}s",
                modifier = Modifier
                    .background(colors.primary, CircleShape)
                    .widthIn(min = 184.dp)
                    .padding(horizontal = 32.dp, vertical = 20.dp),
                color = colors.onPrimary,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}
