package com.pico.notificationpet.content

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.delay

private const val PREFS_NAME = "notification_pet"
private const val KEY_PROMPT_DISMISSED = "notification_prompt_dismissed"
private const val REQUEST_CODE = 1001

@Composable
fun NotificationPermissionPrompt(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var granted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var requested by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(prefs.getBoolean(KEY_PROMPT_DISMISSED, false)) }

    LaunchedEffect(Unit) {
        while (true) {
            granted = hasNotificationPermission(context)
            if (granted) break
            delay(1_000)
        }
    }

    LaunchedEffect(requested) {
        if (!requested) return@LaunchedEffect
        repeat(60) {
            if (hasNotificationPermission(context)) {
                granted = true
                return@LaunchedEffect
            }
            delay(250)
        }
        denied = true
    }

    if (granted || dismissed) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xF2FFF9F0))
            .border(1.dp, Color(0xFFE6D8C4), RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (denied) "系统通知未开启，切到其他应用会漏消息" else "开启通知提醒",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF3B342D),
                maxLines = 1,
            )
            Text(
                text = if (denied) "可在系统设置中重新授权" else "切到其他应用时也能收到消息",
                fontSize = 8.sp,
                color = Color(0xFF9A8D7E),
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(6.dp))
        PromptButton(
            text = if (denied) "设置" else "开启",
            onClick = {
                if (denied) {
                    openNotificationSettings(context)
                } else {
                    requested = true
                    requestNotificationPermission(context)
                }
            },
        )
        Spacer(Modifier.width(5.dp))
        Box(
            modifier = Modifier
                .width(18.dp)
                .clickable {
                    dismissed = true
                    prefs.edit().putBoolean(KEY_PROMPT_DISMISSED, true).apply()
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "×", fontSize = 13.sp, color = Color(0xFF9A8D7E))
        }
    }
}

@Composable
private fun PromptButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF6F6255))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFFFFBF4),
        )
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

private fun requestNotificationPermission(context: Context) {
    val activity = context.findActivity() ?: return
    ActivityCompat.requestPermissions(
        activity,
        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
        REQUEST_CODE,
    )
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
