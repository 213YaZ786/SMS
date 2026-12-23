package com.yaz.sms.feature.thread

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yaz.sms.ui.component.FloatingPane
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons

/**
 * The row above the composer's bar: the members offered while an @ is being typed as compact glass pills, centred,
 * wrapping when they do not fit, after the text styles when Aa shows them. It is there only while it offers something:
 * Send later's clock is no longer here but inside the field at its end, where Signal keeps its quick camera
 * (conversation_input_panel.xml, quick_camera_toggle in quick_attachment_toggle), so nothing over the field appears with
 * the first letter typed and the conversation never jumps (requests.md point 45).
 * https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/res/layout/conversation_input_panel.xml#quick_camera_toggle
 * The offering is Signal's MentionsPickerFragmentV2 over the composer, the query from ComposeText
 * (core/chat/Mentions.kt); the pills wrap in Compose's FlowRow, the recipe of
 * https://developer.android.com/develop/ui/compose/layouts/flow (a row of chips that wraps), drawn as the app's
 * other glass pills (the "Copy tracking number" pill of ThreadScreen: FloatingPane, circle, label large).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MentionLine(
    names: List<String>,
    onMention: (String) -> Unit,
    // The text styles, when shown, on this same row before the pills (the user, 2026-10-28).
    styles: (@Composable () -> Unit)? = null
) {
    val haptics = rememberHaptics()
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = androidx.compose.material3.MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = names.isNotEmpty() || styles != null,
        modifier = Modifier.fillMaxWidth(),
        enter = androidx.compose.animation.fadeIn(motion.defaultEffectsSpec()) + androidx.compose.animation.expandVertically(motion.defaultSpatialSpec()),
        exit = androidx.compose.animation.fadeOut(motion.defaultEffectsSpec()) + androidx.compose.animation.shrinkVertically(motion.defaultSpatialSpec())
    ) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
            // Centred on the whole row (the user, 2026-10-28).
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                styles?.invoke()
                names.forEach { who ->
                    FloatingPane(shape = CircleShape, onClick = {
                        haptics.tick()
                        onMention(who)
                    }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.widthIn(max = 240.dp).padding(horizontal = 14.dp, vertical = 8.dp)
                                .semantics { contentDescription = "Mention $who" }
                        ) {
                            Icon(AppIcons.AlternateEmail, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text(
                                who,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
