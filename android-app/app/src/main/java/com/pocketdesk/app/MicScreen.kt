package com.pocketdesk.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MicScreen(connection: Connection) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) connection.startMic()
    }
    val on = connection.micOn

    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(220.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        if (on) listOf(Color(0xFFFF5C8A), Violet) else listOf(Color(0xFF1C2750), Color(0xFF0F1530)),
                    ),
                )
                .border(2.dp, Brush.linearGradient(listOf(Blue, Violet)), CircleShape)
                .clickable {
                    when {
                        on -> connection.stopMic()
                        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED -> connection.startMic()
                        else -> permission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (on) "মাইক চালু\nবন্ধ করতে চাপুন" else "🎤\nমাইক চালু করুন",
                textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "অ্যাপ খোলা থাকা পর্যন্ত মাইক চলবে।\nPC-র speaker ফোনের কাছে থাকলে শব্দ প্রতিধ্বনি হতে পারে।",
            textAlign = TextAlign.Center,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 13.sp,
        )
    }
}
