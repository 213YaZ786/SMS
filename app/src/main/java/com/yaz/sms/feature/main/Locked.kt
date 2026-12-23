package com.yaz.sms.feature.main

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.yaz.sms.core.security.AppLock
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.LoadingMark
import com.yaz.sms.ui.icon.AppIcons
import org.koin.compose.koinInject

/**
 * Shows [content] only once the user unlocked, when they chose to lock
 * SMS; else straight away. Nothing of the messages is drawn behind.
 * The activity's screen security keeps the window out of captures while the lock is on.
 * https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/main/Locked.kt#Locked
 * The locked screen: the mark, the round lock as the unlock, no words.
 */
@Composable
fun ComponentActivity.Locked(content: @Composable () -> Unit) {
    val store: SettingsStore = koinInject()
    val settings by store.settings.collectAsState()
    // Locked only while the phone has a lock of its own to open it with.
    if (!settings.lock || !AppLock.possible(this)) {
        content()
        return
    }
    val open by AppLock.open.collectAsState()
    LifecycleResumeEffect(Unit) {
        AppLock.back(settings.lockAfterSeconds * 1000L)
        onPauseOrDispose { AppLock.leave() }
    }
    if (open) {
        content()
        return
    }
    val activity = this
    LaunchedEffect(Unit) { AppLock.ask(activity) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            LoadingMark(size = 160.dp, running = false)
        }
        BoldButton(filled = true, shape = CircleShape, onClick = { AppLock.ask(activity) }, modifier = Modifier.size(96.dp)) {
            Icon(AppIcons.Lock, contentDescription = "Unlock", modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(96.dp))
    }
}
