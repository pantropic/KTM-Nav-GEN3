package com.navigator.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.navigator.app.logging.AppLogger
import com.navigator.app.ui.components.ScreenHeader
import com.navigator.app.ui.theme.BarlowCondensed
import com.navigator.app.ui.theme.JetBrainsMono
import com.navigator.app.ui.theme.Ktm

@Composable
fun LogsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lines by AppLogger.lines.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().background(Ktm.Screen).systemBarsPadding(),
    ) {
        ScreenHeader("Logs", onBack = onBack) {
            Text(
                "SHARE", color = Ktm.Orange, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold,
                fontSize = 13.sp, letterSpacing = 1.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .border(1.dp, Ktm.Orange, RoundedCornerShape(7.dp))
                    .clickable {
                        val file = AppLogger.snapshotForShare() ?: return@clickable
                        runCatching {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${com.navigator.app.BuildConfig.APPLICATION_ID}.fileprovider",
                                file,
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Navigator Gen3 log"))
                        }.onFailure { AppLogger.log("App", "!! Could not share the log: $it") }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(lines) { line ->
                Text(line, color = Ktm.TextSecondary, fontFamily = JetBrainsMono, fontSize = 11.sp)
            }
        }
    }
}
