package com.yaz.sms.feature.thread

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.yaz.sms.core.mms.Attachment
import android.content.pm.PackageManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.yaz.sms.ui.component.PageGutter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import com.yaz.sms.core.common.takeWhole
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.runtime.MutableState
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.yaz.sms.core.mms.MmsTransport
import com.yaz.sms.core.security.MediaCheck
import com.yaz.sms.ui.component.FloatingPane
import com.yaz.sms.ui.component.LocalLeftHanded
import com.yaz.sms.ui.component.OneHandedMode
import androidx.compose.foundation.layout.RowScope
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The message being written, floating over the conversation: the text in
 * a pane of glass that grows with it, the SIM it goes from when there are
 * two, how many SMS it makes once it is long, and Send on its own pane.
 */
// contentReceiver is marked experimental, as in Android's recipe (@OptIn(ExperimentalFoundationApi::class)).
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun Composer(
    initial: String,
    quote: String?,
    onClearQuote: () -> Unit,
    modifier: Modifier,
    /** Who wrote the quoted message: null when the user did (shown as "you"). */
    quoteFrom: String? = null,
    restore: String? = null,
    onRestored: () -> Unit = {},
    /** The saved draft, read late from the database: taken only while the field is still empty. */
    lateDraft: String? = null,
    onLateDraftTaken: () -> Unit = {},
    onSchedule: ((String, Int) -> Unit)? = null,
    /** Held, Send offers the effects (and sending later): the text and SIM go there. */
    /** Sends with an effect chosen from the + before the words were written. */
    onSendEffect: ((String, Int, com.yaz.sms.core.sms.Effects.Effect, List<Attachment>) -> Unit)? = null,
    /** The other side sees effects too (the encrypted chat). */
    effectsCarried: Boolean = false,
    /** Over the encrypted chat: the + also offers a poll. */
    onPoll: (() -> Unit)? = null,
    /** Over the encrypted chat: the + also offers a live location; the seconds to share for are given. */
    onLive: ((Int) -> Unit)? = null,
    editing: String? = null,
    onCancelEdit: () -> Unit = {},
    onEdit: (String) -> Unit = {},
    /** What the field holds when the screen pauses or closes, to keep as the draft. */
    onDraft: ((String) -> Unit)? = null,
    /** Media shared from another app, dropped into the attachments once (Bugle's share-intent way in). */
    incoming: List<Attachment>? = null,
    onIncomingTaken: () -> Unit = {},
    /** The other members of a group: typing @ offers them (Signal's mentions picker); empty for one person. */
    mentionNames: List<String> = emptyList(),
    /** The SMS counter only means something for a plain SMS: off for a group MMS and for the encrypted chat. */
    plainSms: Boolean = true,
    /** The + tiles: opened and answered here, drawn by the screen over the conversation (AttachTilesState). */
    tiles: AttachTilesState,
    /** The subject of the message being written, null while its line is closed; no state, no Subject in the +. */
    subject: MutableState<String?>? = null,
    onSend: (String, Int, List<Attachment>) -> Boolean,
    /** Two SIMs: the one the user last picked in this conversation, else the SIM of its last message; kept on a pick. */
    simPicked: Int? = null,
    lastSubId: Int? = null,
    onSimPicked: (Int) -> Unit = {},
    /** Voice to text: a take written out, null or blank when it could not be; null here when the setting is off. */
    writeOut: (suspend (Uri) -> String?)? = null
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    // The field's one source of truth: text, selection and the keyboard's composition live in a TextFieldState,
    // so a word being composed survives every recomposition (state-based BasicTextField, saved like the old
    // rememberSaveable text). https://developer.android.com/develop/ui/compose/text/user-input
    // https://developer.android.com/develop/ui/compose/text/migrate-state-based
    val state = rememberTextFieldState(initial)
    val text = state.text.toString()
    // Where the cursor is, or what is selected: a style wraps it.
    val sel = state.selection
    // The draft kept when the user goes, as AOSP Messaging keeps it on pause
    // (ConversationFragment.onPause -> saveDraft); never a message being edited.
    if (onDraft != null) {
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
        val keep by rememberUpdatedState(if (editing == null) text else null)
        DisposableEffect(lifecycle) {
            val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) keep?.let(onDraft)
            }
            lifecycle.lifecycle.addObserver(watcher)
            onDispose {
                lifecycle.lifecycle.removeObserver(watcher)
                keep?.let(onDraft)
            }
        }
    }
    var formatting by remember { mutableStateOf(false) }
    // A message taken back before it went comes back into the field.
    androidx.compose.runtime.LaunchedEffect(restore) {
        if (restore != null) {
            state.setTextAndPlaceCursorAtEnd(restore)
            onRestored()
        }
    }
    // A draft read late never overwrites what has been typed meanwhile; the cursor lands at its end.
    androidx.compose.runtime.LaunchedEffect(lateDraft) {
        if (lateDraft != null) {
            if (state.text.isEmpty() && editing == null) state.setTextAndPlaceCursorAtEnd(lateDraft)
            onLateDraftTaken()
        }
    }
    // One of the user's own messages being changed: its text in the field until sent or let go.
    var before by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(editing) {
        if (editing != null) {
            before = state.text.toString()
            state.setTextAndPlaceCursorAtEnd(editing)
        }
    }
    val sims = remember { activeSims(context) }
    // Picked here since the composer opened; before that, the pick remembered for this conversation or its last message.
    var pickedSim by rememberSaveable { mutableIntStateOf(SubscriptionManager.INVALID_SUBSCRIPTION_ID) }
    // Read live by the recording's callbacks too.
    val simIndex by rememberUpdatedState(
        getDefaultSelfParticipant(
            sims.map { it.subscriptionId },
            pickedSim.takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID } ?: simPicked,
            lastSubId,
            SubscriptionManager.getDefaultSmsSubscriptionId()
        )
    )
    // Voice to text: set by the screen only when the setting is on and Language is there.
    val writeOutNow by rememberUpdatedState(writeOut)
    var writing by remember { mutableIntStateOf(0) }
    // What goes with the text survives the screen being recreated: saved as each Uri and type.
    var attachments by rememberSaveable(stateSaver = AttachmentsSaver) { mutableStateOf<List<Attachment>>(emptyList()) }
    // DraftMessageData.addAttachments: each one through addOneAttachmentNoNotify (duplicates, the limit, one film),
    // the loop not stopped at the limit, which is said once (dispatchAttachmentLimitReached) in a Toast.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/datamodel/data/DraftMessageData.java#addOneAttachmentNoNotify
    fun add(attachmentsToAdd: List<Attachment>) {
        val mAttachments = attachments.toMutableList()
        var reachedLimit: String? = null
        for (data in attachmentsToAdd) {
            // Don't break out of loop even if limit has been reached.
            addOneAttachmentNoNotify(mAttachments, data, oneVideoOnly = !effectsCarried)?.let { reachedLimit = it }
        }
        attachments = mAttachments
        reachedLimit?.let {
            haptics.reject()
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(incoming) {
        if (!incoming.isNullOrEmpty()) {
            add(incoming)
            onIncomingTaken()
        }
    }
    // A Toast that shows with text already typed too (the field's hint only shows while it is empty): UiUtils.showToastAtBottom.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ComposeMessageView.java#onDraftAttachmentLimitReached
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/datamodel/data/DraftMessageData.java#getIsMessageOverLimit
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/mediapicker/AudioRecordView.java#onRecordButtonTouchDown
    // not ported: onDraftAttachmentLimitReached (add() reports the limit itself, once, as AOSP does)
    // not ported: onRecordButtonTouchDown (VoiceTake starts the recorder; only its maxSize argument is read here)
    fun showToastAtBottom(words: String) {
        Toast.makeText(context, words, Toast.LENGTH_SHORT).show()
    }
    // MmsConfig.get(subId).getMaxMessageSize() of the SIM the message goes from.
    fun getMaxMessageSize(): Int {
        val selfSubId = sims.getOrNull(simIndex)?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val subId = if (selfSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) selfSubId else SubscriptionManager.getDefaultSmsSubscriptionId()
        return MmsTransport.maxSize(context, subId)
    }
    // What a pick or the keyboard brings goes in with the type its bytes prove (MediaCheck.typeFor, as keepFromKeyboard
    // does), not the provider's claim. Outside the encrypted chat a sound or a file that would take the message over the
    // carrier's size is refused now, not after the undo delay (getIsMessageOverLimit; a picture is shrunk and a film
    // cut down by the sender), and a GIF over it is said to go as a still picture (MmsTransport.send keeps a GIF whole
    // only when it fits).
    fun addPickedAttachments(attachmentsPicked: List<Pair<Uri, String?>>) {
        val attachmentsToAdd = ArrayList<Attachment>()
        val mAttachments = attachments.toMutableList()
        val maxMessageSize = getMaxMessageSize() - 2 * 1024
        for ((contentUri, contentType) in attachmentsPicked) {
            val attachment = Attachment(contentUri, MediaCheck.typeFor(context, contentUri, contentType ?: "application/octet-stream"))
            if (!effectsCarried && getAttachmentCount(mAttachments) < getAttachmentLimit()) {
                if (getIsMessageOverLimit(context, mAttachments + attachment, maxMessageSize)) {
                    haptics.reject()
                    showToastAtBottom("Too large for a message")
                    continue
                }
                if (attachment.contentType == "image/gif" && getContentSize(context, contentUri) > maxMessageSize) {
                    showToastAtBottom("GIF too large, it goes as a still picture")
                }
            }
            mAttachments.add(attachment)
            attachmentsToAdd.add(attachment)
        }
        add(attachmentsToAdd)
    }
    // ComposeMessageView's host.warnOfExceedingMessageLimit, said before a picker opens that could add nothing.
    fun warnOfExceedingMessageLimit(sending: Boolean, tooManyVideos: Boolean) {
        haptics.reject()
        showToastAtBottom(if (tooManyVideos) VIDEO_LIMIT_SAID else LIMIT_REACHED_SAID)
    }
    // The pickers of the + (photos, the camera, a file, a contact), each result through addPickedAttachments or add.
    // https://raw.githubusercontent.com/element-hq/element-x-android/develop/libraries/mediapickers/impl/src/main/kotlin/io/element/android/libraries/mediapickers/impl/DefaultPickerProvider.kt#registerCameraPhotoPicker
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/datamodel/data/DraftMessageData.java#addOneAttachmentNoNotify
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ComposeMessageView.java#onDraftAttachmentLimitReached
    // not ported: addOneAttachmentNoNotify (AttachArc.kt, called by add)
    // not ported: onDraftAttachmentLimitReached (warnOfExceedingMessageLimit above)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // The picker holds what is still free of the 5 (PickMultipleVisualMedia needs at least 2: the extra is dropped
    // below with the limit said); remembered by that number so the launcher is not registered again at each frame.
    val pickRoom = attachmentRoom(attachments)
    val pickContract = remember(pickRoom) { ActivityResultContracts.PickMultipleVisualMedia(maxOf(2, pickRoom)) }
    val pick = rememberLauncherForActivityResult(pickContract) { uris ->
        val room = attachmentRoom(attachments)
        if (uris.size > room) warnOfExceedingMessageLimit(sending = false, tooManyVideos = false)
        addPickedAttachments(uris.take(room).map { it to context.contentResolver.getType(it) })
    }
    val camera = registerCameraPhotoPicker { uri ->
        if (uri != null) scope.launch {
            val photo = withContext(Dispatchers.IO) { keepPhoto(context) }
            if (photo != null) add(listOf(photo)) else showToastAtBottom("Could not keep the photo")
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) addPickedAttachments(listOf(uri to context.contentResolver.getType(uri)))
    }
    val person = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            val card = contactCard(context, uri)
            if (card != null) add(listOf(Attachment(card, "text/x-vcard"))) else showToastAtBottom("Could not read this contact")
        }
    }
    // Where the phone is, once, into the words: the user sends it or not.
    var locating by remember { mutableStateOf(false) }
    var lost by remember { mutableStateOf(false) }
    fun placeHere() {
        locating = true
        // The hint says it while the field is empty; with words typed it does not show, so a Toast says it too.
        if (state.text.isNotEmpty()) showToastAtBottom("Finding where you are…")
        scope.launch {
            val here = com.yaz.sms.core.sms.HereNow.find(context)
            locating = false
            if (here == null) {
                haptics.reject()
                if (state.text.isNotEmpty()) showToastAtBottom("Not found: is location on?")
                // Said in the field a moment: location off, or no fix within the time.
                lost = true
                kotlinx.coroutines.delay(3000)
                lost = false
            } else {
                haptics.done()
                val link = com.yaz.sms.core.sms.HereNow.link(here)
                val now = state.text.toString()
                state.setTextAndPlaceCursorAtEnd(if (now.isBlank()) "📍 $link" else now.trimEnd() + "\n📍 " + link)
            }
        }
    }
    // Refused for good, the dialog says so and opens Android's settings page (ui/component/PermissionHelp.kt).
    val askPlace = com.yaz.sms.ui.component.rememberPermissionAsk(
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        title = "Location is off",
        message = "To share a place",
        onRefused = { haptics.reject() }
    ) { placeHere() }
    // The live location's durations; the location permission is asked first, as for a place (HereNow).
    var choosingLive by remember { mutableStateOf(false) }
    // Live location needs a location source on: every provider off is said, never a silent nothing.
    val chooseLive: () -> Unit = {
        if (context.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == true) {
            choosingLive = true
        } else {
            haptics.reject()
            showToastAtBottom("Location is off")
        }
    }
    val askLive = com.yaz.sms.ui.component.rememberPermissionAsk(
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        title = "Location is off",
        message = "To share your live location",
        onRefused = { haptics.reject() }
    ) { chooseLive() }
    // The subject line over the field, opened by the + (Subject) and closed by its cross, the keyboard following it.
    // AOSP Messaging's MmsConfig.getMaxSubjectLength is 40 by default.
    val subjectText = subject?.value
    val mSubjectView = remember { androidx.compose.ui.focus.FocusRequester() }
    val mComposeEditText = remember { androidx.compose.ui.focus.FocusRequester() }
    var requestSubjectFocus by remember { mutableStateOf(false) }
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-24.0/src/com/android/messaging/ui/conversation/ComposeMessageView.java#showSubjectEditor
    fun showSubjectEditor() {
        // show the subject editor
        if (subject != null && subject.value == null) {
            subject.value = ""
            requestSubjectFocus = true
        }
    }
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-24.0/src/com/android/messaging/ui/conversation/ComposeMessageView.java#hideSubjectEditor
    fun hideSubjectEditor() {
        subject?.value = null
        mComposeEditText.requestFocus()
    }
    // The + open: the screen's AttachTilesState, which draws the tiles.
    var arcOpen by tiles::showAttachmentSourcePicker
    // How far the finger has slid to cancel or to lock a voice message (the take itself is the delegate's, below).
    // The effect picked from the + before writing, and its chooser; kept when the screen is recreated.
    var armed by rememberSaveable(stateSaver = EffectSaver) { mutableStateOf<com.yaz.sms.core.sms.Effects.Effect?>(null) }
    var choosingEffect by remember { mutableStateOf(false) }
    // What a pick of the + does, set where the launchers are known; the screen's tiles call it.
    val pickDrop = tiles.pickDrop
    var slide by remember { mutableStateOf(0f) }
    var rise by remember { mutableStateOf(0f) }
    val askMic = com.yaz.sms.ui.component.rememberPermissionAsk(
        arrayOf(Manifest.permission.RECORD_AUDIO),
        title = "Microphone is off",
        message = "To record a voice message",
        onRefused = { haptics.reject() }
    ) { }
    // The voice message: Voice.kt's delegate holds the take, and this handler is what the finger on the mic calls, as
    // Signal's InputPanel answers MicrophoneRecorderView (a release under the minimum says how to record; a release
    // after it ends the take and sends it; sliding away throws it away; anything else keeps it in the bar).
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/components/InputPanel.java#onRecordReleased
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/components/MicrophoneRecorderView.java#onTouch
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversation/v2/VoiceMessageRecordingDelegate.kt#VoiceMessageRecordingDelegate
    // not ported: onTouch (Voice.kt)
    // not ported: hasActiveSession (Voice.kt)
    // not ported: onRecorderStarted (Voice.kt)
    // not ported: onRecorderLocked (Voice.kt)
    // not ported: onRecorderFinished (Voice.kt)
    // not ported: onRecorderCanceled (Voice.kt)
    // not ported: onRecordSaveDraft (Voice.kt)
    // not ported: vibrateAndResetOrientation (Voice.kt)
    // not ported: beginRecording (Voice.kt)
    // not ported: Session (Voice.kt, no Rx here)
    // not ported: onSubscribe (Voice.kt, no Rx here)
    // not ported: onSuccess (Voice.kt, no Rx here)
    // not ported: onError (Voice.kt, no Rx here)
    // not ported: dispose (Voice.kt, no Rx here)
    // not ported: isDisposed (Voice.kt, no Rx here)
    // not ported: savePeriodicDraftSnapshot (Voice.kt)
    // not ported: completeRecording (Voice.kt)
    // not ported: discardRecording (Voice.kt)
    // not ported: saveDraft (Voice.kt)
    val onSendNow by rememberUpdatedState(onSend)
    val askMicNow by rememberUpdatedState(askMic)
    val addNow by rememberUpdatedState(::add)
    val inEncryptedChat by rememberUpdatedState(effectsCarried)
    val recordingDelegate = remember {
        VoiceMessageRecordingDelegate(context, haptics, object : VoiceMessageRecordingDelegate.SessionCallback {
            override fun onSessionWillBegin() {
                haptics.tick()
            }

            override fun sendVoiceNote(file: File) {
                val sub = sims.getOrNull(simIndex)?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                val uri = runCatching { FileProvider.getUriForFile(context, context.packageName + ".mms", file) }.getOrNull() ?: return
                // Voice to text: nothing goes yet, the take is written out into the field.
                if (writeOutNow != null) saveEphemeralVoiceNoteDraft(file)
                else if (onSendNow("", sub, listOf(Attachment(uri, "audio/mp4")))) haptics.done() else haptics.reject()
            }

            override fun cancelEphemeralVoiceNoteDraft(file: File) {
                file.delete()
            }

            override fun saveEphemeralVoiceNoteDraft(file: File) {
                val uri = runCatching { FileProvider.getUriForFile(context, context.packageName + ".mms", file) }.getOrNull() ?: return
                val attachment = Attachment(uri, "audio/mp4")
                // Attached first, so nothing is lost if it cannot be written out.
                addNow(listOf(attachment))
                val writeOutOnce = writeOutNow ?: return
                val attached = attachment in attachments
                writing++
                if (state.text.isNotEmpty()) showToastAtBottom("Writing it out…")
                scope.launch {
                    val words = try { writeOutOnce(uri) } finally { writing-- }
                    // Nothing written out, or the recording sent or removed meanwhile: left as it is.
                    if (words.isNullOrBlank() || (attached && attachment !in attachments)) return@launch
                    attachments = attachments - attachment
                    val now = state.text.toString()
                    state.setTextAndPlaceCursorAtEnd(if (now.isBlank()) words else now.trimEnd() + " " + words)
                    haptics.done()
                }
            }

            override fun onRecorderUnavailable() {
                haptics.reject()
                showToastAtBottom("Could not start the microphone")
            }

            override fun onRecorderFailed() {
                haptics.reject()
                showToastAtBottom("Recording stopped, try again")
            }

            override fun onMaximumSize() {
                showToastAtBottom("Longest voice message for MMS reached")
            }
        }, maxBytes = { if (inEncryptedChat) 0L else (getMaxMessageSize() - 2 * 1024).toLong() })
    }
    val take = recordingDelegate.session
    val recordingHandler = remember(recordingDelegate) {
        object : AudioRecordingHandler {
            override fun onRecordPermissionRequired() {
                askMicNow()
            }

            override fun onRecorderAlreadyInUse() {
                haptics.reject()
                showToastAtBottom("The microphone is in use")
            }

            override fun onRecordPressed() {
                recordingDelegate.onRecorderStarted()
            }

            override fun onRecordReleased() {
                if (!recordingDelegate.hasActiveSession()) return
                val elapsedTime = recordingDelegate.elapsedTime()
                if (elapsedTime >= VoiceTake.MIN_MS) {
                    recordingDelegate.onRecorderFinished()
                } else {
                    showToastAtBottom("Hold to record, let go to send")
                    recordingDelegate.onRecorderCanceled(true)
                }
            }

            override fun onRecordMoved(offsetX: Float, offsetY: Float) {
                slide = offsetX
                rise = offsetY
            }

            override fun onRecordCanceled(byUser: Boolean) {
                recordingDelegate.onRecorderCanceled(byUser)
            }

            override fun onRecordLocked() {
                recordingDelegate.onRecorderLocked()
            }

            override fun onRecordSaved() {
                recordingDelegate.onRecordSaveDraft()
            }
        }
    }
    // The screen pausing keeps the take as a chip, never sent and never lost; its end throws it away (Element X's
    // handleLifecycleEvent, in the delegate).
    val recordingLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(recordingLifecycle, recordingDelegate) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event -> recordingDelegate.handleLifecycleEvent(event) }
        recordingLifecycle.lifecycle.addObserver(watcher)
        onDispose {
            recordingLifecycle.lifecycle.removeObserver(watcher)
            recordingDelegate.onRecorderCanceled(byUser = true)
        }
    }
    // A photo needs the camera allowed when the app declares it, or the phone's camera app is refused
    // https://developer.android.com/media/camera/camera-intents
    fun takePhoto() {
        // startActivity throws ActivityNotFoundException when no app handles ACTION_IMAGE_CAPTURE; said, never silent.
        // https://developer.android.com/media/camera/camera-intents
        try {
            camera.launch()
        } catch (e: android.content.ActivityNotFoundException) {
            android.util.Log.w("Composer", "camera: " + e.javaClass.simpleName)
            haptics.reject()
            android.widget.Toast.makeText(context, "No camera app opened", android.widget.Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            android.util.Log.w("Composer", "camera: " + e.javaClass.simpleName)
            haptics.reject()
            android.widget.Toast.makeText(context, "The camera app refused", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val askCamera = com.yaz.sms.ui.component.rememberPermissionAsk(
        arrayOf(Manifest.permission.CAMERA),
        title = "Camera is off",
        message = "To take a photo",
        onRefused = { haptics.reject() }
    ) { takePhoto() }
    // A video from the phone's camera app, as Fossify Messages records one. Only another app's content:// is taken
    // (never one of this app's own providers), then it goes the way of a picked film.
    // https://raw.githubusercontent.com/FossifyOrg/Messages/main/app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt#addAttachment
    fun addAttachment(uri: Uri) {
        val owner = context.packageManager.resolveContentProvider(uri.authority.orEmpty(), 0)?.packageName
        // Nothing is asked of a refused address, one with no owner Android resolves included (keepFromKeyboard).
        val refused = uri.scheme != android.content.ContentResolver.SCHEME_CONTENT || owner == null || owner == context.packageName
        val mimeType = if (refused) null else context.contentResolver.getType(uri)
        if (mimeType == null) {
            showToastAtBottom("Could not keep the video")
            return
        }
        addPickedAttachments(listOf(uri to mimeType))
    }
    // https://raw.githubusercontent.com/FossifyOrg/Messages/main/app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt#onActivityResult
    // not ported: saveAttachments, addContactAttachment (in app/src/main/java/com/yaz/sms/feature/thread/Composer.kt#Composer)
    fun onActivityResult(resultCode: Int, resultData: Intent?) {
        if (resultCode != Activity.RESULT_OK) return
        val data = resultData?.data
        if (data != null) {
            addAttachment(data)
        }
    }
    val startActivityForResult = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        onActivityResult(result.resultCode, result.data)
    }
    // https://raw.githubusercontent.com/FossifyOrg/Messages/main/app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt#launchActivityForResult
    fun launchActivityForResult(intent: Intent) {
        try {
            startActivityForResult.launch(intent)
        } catch (e: ActivityNotFoundException) {
            showToastAtBottom("No camera app opened")
        } catch (e: Exception) {
            showToastAtBottom("The camera app refused")
        }
    }
    // https://raw.githubusercontent.com/FossifyOrg/Messages/main/app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt#launchCaptureVideoIntent
    fun launchCaptureVideoIntent() {
        val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
        launchActivityForResult(intent)
    }
    // The camera permission the app declares, asked as for a photo.
    val askCameraForVideo = com.yaz.sms.ui.component.rememberPermissionAsk(
        arrayOf(Manifest.permission.CAMERA),
        title = "Camera is off",
        message = "To record a video",
        onRefused = { haptics.reject() }
    ) { launchCaptureVideoIntent() }
    // The theme's springs for the composer's motion (point 55): the field's veil while the + is open an effect on a part of
    // the screen (defaultEffectsSpec); the icons swapping in the field and on Send small components, their scale and size
    // on fastSpatialSpec, their fades on fastEffectsSpec (MotionScheme.expressive()).
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    val veil by animateFloatAsState(if (arcOpen) 0.35f else 1f, motion.defaultEffectsSpec(), label = "veil")
    // Google Messages counts only a plain SMS (one SMS is 160 characters; an MMS or a chat message has no such limit):
    // nothing is counted over a group MMS or the encrypted chat.
    val withSubject = !subjectText.isNullOrBlank()
    val length = remember(text, attachments, plainSms, withSubject) { if (!plainSms || text.isBlank() || attachments.isNotEmpty() || withSubject) null else SmsMessage.calculateLength(text, false) }
    val canSend = text.isNotBlank() || attachments.isNotEmpty() || withSubject
    // Send growing, a small component's spatial move: MotionScheme.expressive()'s fastSpatialSpec, read from the theme.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val lift by animateFloatAsState(if (canSend) 1f else 0.86f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "send")

    // On the page gutter, the top's own (FloatingTop), so the + and Send line up with the top's buttons and the bubbles.
    // https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/Insets.kt#PageGutter
    Column(modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 8.dp), horizontalAlignment = Alignment.End) {
        // The SMS counter is in Send's column (below), never a row of its own here.
        // The message being answered or changed, until sent or let go.
        // Coming and going as a part of the screen: its height on defaultSpatialSpec, its fade on defaultEffectsSpec.
        androidx.compose.animation.AnimatedVisibility(
            visible = quote != null || editing != null,
            enter = fadeIn(motion.defaultEffectsSpec()) + androidx.compose.animation.expandVertically(motion.defaultSpatialSpec()),
            exit = fadeOut(motion.defaultEffectsSpec()) + androidx.compose.animation.shrinkVertically(motion.defaultSpatialSpec())
        ) {
            var shown by remember { mutableStateOf("") }
            var shownFrom by remember { mutableStateOf<String?>(null) }
            (editing ?: quote)?.let {
                shown = it
                shownFrom = if (editing != null) null else quoteFrom
            }
            val changing = editing != null
            // Element X's ReplyToModeView: the sender's name, the words under it (two lines, one at a large font), and a
            // close button that alone clears it; the pane itself does nothing (Signal's QuoteView in the input panel has its
            // dismiss button the same way).
            // https://github.com/element-hq/element-x-android/blob/develop/libraries/textcomposer/impl/src/main/kotlin/io/element/android/libraries/textcomposer/ComposerModeView.kt
            // https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/components/QuoteView.java
            // Material 3's shape scale: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Shapes.kt
            FloatingPane(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                val dense = androidx.compose.ui.platform.LocalDensity.current.let { it.density * it.fontScale >= 3.5f }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 4.dp)) {
                    Icon(if (changing) AppIcons.Create else AppIcons.Reply, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f).padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
                        Text(
                            if (changing) "Editing" else "Replying to ${shownFrom ?: "you"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            shown,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (dense) 1 else 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    // A transparent round tap target of 48 dp inside the glass.
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (changing) "Cancel editing" else "Cancel reply") {
                            haptics.tick()
                            if (changing) {
                                state.setTextAndPlaceCursorAtEnd(before)
                                onCancelEdit()
                            } else {
                                onClearQuote()
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(AppIcons.Close, contentDescription = if (changing) "Cancel editing" else "Cancel reply", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        if (choosingEffect) EffectSheet(
            carried = effectsCarried,
            words = text,
            canSend = onSendEffect != null && canSend,
            // Send later: the typed words only, as the clock offers it (laterReady's own conditions).
            onLater = if (onSchedule != null && editing == null && take == null && text.isNotBlank() && attachments.isEmpty() && !withSubject) ({
                choosingEffect = false
                val sub = sims.getOrNull(simIndex)?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                onSchedule.invoke(text, sub)
                state.clearText()
            }) else null,
            onSend = { effect ->
                choosingEffect = false
                val sub = sims.getOrNull(simIndex)?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                onSendEffect?.invoke(text, sub, effect, attachments)
                state.clearText()
                attachments = emptyList()
            },
            onDismiss = { choosingEffect = false }
        )
        // The styles: a tap wraps the selection (or the word) in one. Shown on MentionLine's row, over the field, once Aa
        // is on. Only in the encrypted chat (effectsCarried): over SMS and MMS the marks would reach the other phone as symbols.
        // Each a round pane at Material's minimum interactive size (LocalMinimumInteractiveComponentSize, 48 dp) around its
        // 24 dp icon, as Material's own icon buttons reserve it.
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
        val styleButtons: (@Composable () -> Unit)? = if (effectsCarried && formatting && text.isNotEmpty() && take == null) ({
            listOf(
                com.yaz.sms.core.sms.Markup.Style.BOLD to AppIcons.FormatBold,
                com.yaz.sms.core.sms.Markup.Style.ITALIC to AppIcons.FormatItalic,
                com.yaz.sms.core.sms.Markup.Style.UNDERLINE to AppIcons.FormatUnderlined,
                com.yaz.sms.core.sms.Markup.Style.STRIKE to AppIcons.FormatStrikethrough
            ).forEach { (style, icon) ->
                FloatingPane(shape = CircleShape, onClick = {
                    haptics.tick()
                    val (t, r) = com.yaz.sms.core.sms.Markup.wrap(text, sel.min, sel.max, style)
                    state.edit {
                        replace(0, this.length, t)
                        selection = androidx.compose.ui.text.TextRange(r.first, r.last)
                    }
                }) {
                    Box(Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = style.name.lowercase(), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }) else null
        // The members offered while an @ is being typed: a tap puts "@Name " in its place. Signal's
        // MentionsPickerFragmentV2 over the composer, the query from ComposeText (core/chat/Mentions.kt).
        val mentionQuery = if (mentionNames.isEmpty() || sel.length > 0 || take != null || editing != null) null else com.yaz.sms.core.chat.Mentions.queryAt(text, sel.end)
        val mentionMatches = mentionQuery?.let { com.yaz.sms.core.chat.Mentions.search(mentionNames, it.text) }.orEmpty()
        if (choosingLive && onLive != null) LiveDurationSheet(
            onPick = { seconds ->
                choosingLive = false
                onLive(seconds)
            },
            onDismiss = { choosingLive = false }
        )
        val drops = Drop.entries.filter { (it != Drop.POLL || onPoll != null) && (it != Drop.EFFECTS || onSendEffect != null) && (it != Drop.LIVE || onLive != null) && (it != Drop.SUBJECT || subject != null) }
        // What the + offers, and a voice message being recorded (the tiles then stand aside), handed to the screen that
        // draws the tiles over the conversation, never in this column (AttachTilesState). Published once the composition
        // is applied, as Compose's SideEffect publishes state to what this composable does not own.
        // https://developer.android.com/develop/ui/compose/side-effects
        androidx.compose.runtime.SideEffect {
            tiles.drops = drops
            tiles.recording = take != null
        }
        // Send later's clock, inside the field at its end once there are words (the field's own icons, below).
        // A subject has no place in a scheduled message: no clock with one.
        val laterReady = onSchedule != null && editing == null && take == null && text.isNotBlank() && attachments.isEmpty() && !withSubject
        // Send later: the clock's tap, and Send held (Signal's SendButton long press opens the scheduled send).
        fun sendLater() {
            val sub = sims.getOrNull(simIndex)?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
            onSchedule?.invoke(text, sub)
            state.clearText()
        }
        // The members offered while an @ is typed, and the styles once Aa is on, on the row over the bar (MentionLine).
        MentionLine(
            names = mentionMatches,
            onMention = { who ->
                val (t, c) = com.yaz.sms.core.chat.Mentions.insert(text, sel.end, who)
                state.edit {
                    replace(0, this.length, t)
                    selection = androidx.compose.ui.text.TextRange(c)
                }
            },
            styles = styleButtons
        )
        // The mic grows while it records; the recording pane and the lock follow this one value.
        val micScale = rememberMicScale(take != null && take?.locked == false)
        // The bar's four parts, laid in this order, or the other way round when Left-handed (Send and the mic first, the
        // + last), as FlorisBoard's ImeUi lays its panel before or after the keyboard by OneHandedMode. The buttons move;
        // the mic's gestures and the text direction are as they are.
        // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
        // not ported: ImeUi's keyboard, IME window and OneHandedPanel's sizes (only the side each part is laid on)
        val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END
        val recording = take
        val attachSlot: @Composable RowScope.() -> Unit = {
            if (recording != null && recording.locked) {
                // Locked: the hand is free; this throws the recording away.
                FloatingPane(shape = CircleShape, onClick = {
                    recordingHandler.onRecordCanceled(true)
                }, modifier = Modifier.size(52.dp)) {
                    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Delete, contentDescription = "Discard the recording", tint = MaterialTheme.colorScheme.error)
                    }
                }
            } else if (recording == null) {
                pickDrop.value = { drop ->
                // The cap of 5 is said when a tile that adds something is tapped with no room left.
                val full = attachmentRoom(attachments) == 0
                // A + tile whose app is missing says so (startActivity throws ActivityNotFoundException).
                try {
                    when (drop) {
                        // An effect is chosen, then sits in the bar: the message goes only on Send.
                        Drop.EFFECTS -> choosingEffect = true
                        Drop.PHOTOS -> if (full) warnOfExceedingMessageLimit(sending = false, tooManyVideos = false)
                            else pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        Drop.CAMERA ->
                            if (full) warnOfExceedingMessageLimit(sending = false, tooManyVideos = false)
                            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) takePhoto()
                            else askCamera()
                        Drop.VIDEO ->
                            if (full) warnOfExceedingMessageLimit(sending = false, tooManyVideos = false)
                            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCaptureVideoIntent()
                            else askCameraForVideo()
                        Drop.FILE -> if (full) warnOfExceedingMessageLimit(sending = false, tooManyVideos = false)
                            else file.launch(arrayOf("*/*"))
                        Drop.CONTACT -> if (full) warnOfExceedingMessageLimit(sending = false, tooManyVideos = false)
                            else person.launch(null)
                        Drop.POLL -> onPoll?.invoke()
                        Drop.PLACE -> if (com.yaz.sms.core.sms.HereNow.allowed(context)) placeHere()
                            else askPlace()
                        Drop.LIVE -> if (com.yaz.sms.core.sms.HereNow.allowed(context)) chooseLive()
                            else askLive()
                        Drop.SUBJECT -> showSubjectEditor()
                    }
                } catch (e: android.content.ActivityNotFoundException) {
                    android.util.Log.w("Composer", "pick: " + e.javaClass.simpleName)
                    haptics.reject()
                    showToastAtBottom("No app to pick this")
                } catch (e: RuntimeException) {
                    android.util.Log.w("Composer", "pick: " + e.javaClass.simpleName)
                }
            }
                AttachArc(open = arcOpen, onOpen = { arcOpen = it }, drops = drops) { }
            }
        }
        val simSlot: @Composable RowScope.() -> Unit = {
            if (sims.size > 1 && recording == null) {
                FloatingPane(shape = CircleShape, onClick = {
                    haptics.tick()
                    pickedSim = sims[(simIndex + 1) % sims.size].subscriptionId
                    onSimPicked(pickedSim)
                },modifier = Modifier.defaultMinSize(52.dp, 52.dp)) {
                    // A round of 52 dp that grows with its words (labelSmall at 14 sp, the 200 % font): a minimum, never a
                    // size (requests.md point 37), as the unread badge's round in this app.
                    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/ui/theme/Type.kt#Typography
                    Box(Modifier.defaultMinSize(52.dp, 52.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text("SIM ${simIndex + 1}", style = MaterialTheme.typography.labelSmall, softWrap = false)
                    }
                }
            }
        }
        val fieldSlot: @Composable RowScope.() -> Unit = {
            if (recording != null) {
                // The grown mic (52 dp, up to 1.5x) takes half its growth on each side: the pane narrows at the
                // same pace (end padding = (scale - 1) * 26 dp), so they never touch. Never negative: the spring undershoots.
                Column(Modifier.weight(1f).padding(end = (26.dp * (micScale - 1f)).coerceAtLeast(0.dp))) {
                    // Left-handed, the mic sits at the edge: there is no room to slide left, so the words are left out.
                    if (!recording.locked && oneHandedMode == OneHandedMode.END) Text(
                        "‹ Slide to cancel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, bottom = 6.dp).graphicsLayer { translationX = slide * 0.5f }
                    )
                    FloatingPane(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.fillMaxWidth()) {
                        VoiceLevels(recording, Modifier.padding(vertical = 12.dp))
                    }
                }
            } else FloatingPane(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.weight(1f).graphicsLayer { alpha = veil }) {
              Column {
                // The subject, on its own line over the words, with the cross that takes it away (AOSP's subject_view and
                // delete_subject_button), laid out as the reply's row over the field: words, then a 48 dp round target.
                // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/thread/Composer.kt#L559-L594
                // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-24.0/src/com/android/messaging/ui/conversation/ComposeMessageView.java#hideSubjectEditor
                if (subject != null && subjectText != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 4.dp)) {
                        Box(Modifier.weight(1f).padding(start = 4.dp, end = 4.dp, top = 8.dp)) {
                            if (subjectText.isEmpty()) Text("Subject", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            BasicTextField(
                                value = subjectText,
                                onValueChange = { subject.value = it.replace('\n', ' ').takeWhole(40) },
                                textStyle = MaterialTheme.typography.titleSmall.copy(color = LocalContentColor.current),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier.fillMaxWidth().focusRequester(mSubjectView)
                                    .then(if (subjectText.isEmpty()) Modifier.semantics { contentDescription = "Subject" } else Modifier)
                            )
                            androidx.compose.runtime.LaunchedEffect(requestSubjectFocus) {
                                if (requestSubjectFocus) {
                                    mSubjectView.requestFocus()
                                    requestSubjectFocus = false
                                }
                            }
                        }
                        // A transparent round tap target of 48 dp inside the glass.
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Delete subject") {
                                haptics.tick()
                                hideSubjectEditor()
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.Close, contentDescription = "Delete subject", modifier = Modifier.size(20.dp))
                        }
                    }
                }
                // An effect chosen from the +, inside the bar with the words it goes with.
                armed?.let { effect ->
                    val face = effectFaces.firstOrNull { it.first == effect }?.second
                    // The pill at Material's minimum interactive size (48 dp) inside its clickable, its words and its 24 dp
                    // cross centred in it, as the reply chips over the field (ReplyChips).
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable(onClickLabel = "No effect") { haptics.tick(); armed = null }
                            .minimumInteractiveComponentSize()
                            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        Text((face?.first ?: "✨") + "  " + (face?.second ?: "Effect"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Icon(AppIcons.Close, contentDescription = "No effect", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(start = 6.dp).then(DefaultIconSizeModifier))
                    }
                }
                // What goes with the text, inside the bar it leaves with, each with its cross.
                if (attachments.isNotEmpty()) {
                    // Wrapped, never sideways: five chips with names do not fit one line of a phone.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp)
                    ) {
                        attachments.forEach { a ->
                            val picture by rememberPicture(a.uri, 240)
                            val label by rememberReturnCursor(a)
                            Box {
                                // A picture is its square; a file, a card or a sound grows to hold its name and size.
                                Box(
                                    Modifier.padding(top = 8.dp, end = 8.dp).widthIn(min = 66.dp, max = 132.dp).heightIn(min = 66.dp).clip(ShapeDefaults.Large)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(66.dp)) }
                                        ?: Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                            Icon(
                                                when {
                                                    a.contentType.contains("vcard") -> AppIcons.ContactPage
                                                    a.contentType.startsWith("video") -> AppIcons.Play
                                                    a.contentType.startsWith("audio") -> AppIcons.Mic
                                                    else -> AppIcons.AttachFile
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            // A voice message made here is named "voice-<time>.m4a": it is just a voice message.
                                            val shownName = label?.first?.let { if (it.startsWith("voice-")) "Voice message" else it }
                                            shownName?.let { Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                                            val shownSize = label?.second ?: 0L
                                            if (shownSize > 0) Text(android.text.format.Formatter.formatShortFileSize(context, shownSize), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                }
                                // The cross drawn small on the corner, its target Material's minimum interactive size (48 dp)
                                // centred on it inside the clickable (the node lays out at least that and centres what it
                                // holds), moved 8 dp out so its middle stays on the round; the icon at Material's 24 dp.
                                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                                Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp).clip(CircleShape)
                                        .clickable(onClickLabel = "Remove") {
                                            haptics.tick()
                                            attachments = attachments.toMutableList().also { removeAttachment(it, a) }
                                        }
                                        .minimumInteractiveComponentSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.inverseSurface).padding(4.dp)) {
                                        Icon(AppIcons.Close, contentDescription = "Remove", tint = MaterialTheme.colorScheme.inverseOnSurface, modifier = DefaultIconSizeModifier)
                                    }
                                }
                            }
                        }
                    }
                }
              // The field and its own icons at its end, as Signal's compose bubble: the editor's container ends at
              // attachment_barrier, the start of quick_attachment_toggle, the row of in-field buttons at the bubble's end
              // and bottom (quick_camera_toggle in it). This Row is that barrier: the words end where the icons start, and
              // the icons sit inside the field, never on a row of their own over it.
              // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/res/layout/conversation_input_panel.xml#quick_camera_toggle
              Row(verticalAlignment = Alignment.Bottom) {
                // Signal's quick camera, shown while nothing is written or waiting.
                val quickCamera = text.isEmpty() && attachments.isEmpty() && editing == null
                // Aa: only in the encrypted chat (over SMS and MMS the marks would reach the other phone as symbols).
                val styleToggle = effectsCarried && text.isNotEmpty()
                val inField = quickCamera || styleToggle || laterReady
                Box(Modifier.weight(1f).padding(start = 18.dp, end = if (inField) 0.dp else 18.dp, top = 15.dp, bottom = 15.dp)) {
                    val hint = if (writing > 0) "Writing it out…" else if (locating) "Finding where you are…" else if (lost) "Not found: is location on?" else if (attachments.isNotEmpty()) "Add a message, or send" else if (armed != null) "Your message, with its effect" else "Message"
                    if (text.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val faded = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    val mentionInk = MaterialTheme.colorScheme.primary
                    // State-based BasicTextField: the keyboard's composition is kept by the state, never rebuilt.
                    // https://developer.android.com/develop/ui/compose/text/migrate-state-based
                    // Part of a mention taken away: all of it goes, the @ stays (Signal's MentionDeleter), as an
                    // InputTransformation (the migration guide: onValueChange filters become InputTransformation).
                    val mentionDeleter = remember(mentionNames) {
                        if (mentionNames.isEmpty()) null else InputTransformation {
                            val cut = com.yaz.sms.core.chat.Mentions.afterEdit(originalText.toString(), asCharSequence().toString(), mentionNames)
                            if (cut != null) {
                                val whole = onWholeCharacters(cut.first, cut.second)
                                replace(0, this.length, whole)
                                selection = androidx.compose.ui.text.TextRange(cut.second)
                            }
                        }
                    }
                    // The styles show as they are written, their marks faint; the members named stand out: display
                    // only, as an OutputTransformation (the guide: visualTransformation becomes OutputTransformation;
                    // spans only, so offsets stay the identity).
                    val markupOutput = remember(faded, mentionInk, mentionNames) {
                        OutputTransformation {
                            markupHint(asCharSequence().toString(), faded, mentionInk, mentionNames).spanStyles.forEach {
                                addStyle(it.item, it.start, it.end)
                            }
                        }
                    }
                    // A GIF, sticker or picture from the keyboard becomes an attachment, by the same path as the +
                    // menu's picks (add(): the cap of 5). Android's recipe: a ReceiveContentListener remembered, kept
                    // when the content is an image, each ClipData.Item's Uri taken and the item marked consumed
                    // (https://developer.android.com/develop/ui/compose/touch-input/copy-and-paste, snippet
                    // https://github.com/android/snippets/blob/main/compose/snippets/src/main/java/com/example/compose/snippets/touchinput/CopyAndPaste.kt),
                    // then Modifier.contentReceiver on the BasicTextField(state). The keyboard's read grant lasts only
                    // while this listener runs, so the bytes are copied into the app's cache here (keepFromKeyboard).
                    val receiveImages = remember {
                        ReceiveContentListener { content ->
                            if (content.hasMediaType(MediaType.Image)) {
                                content.consume { item ->
                                    val uri = item.uri
                                    if (uri != null) {
                                        if (attachmentRoom(attachments) == 0) {
                                            warnOfExceedingMessageLimit(sending = false, tooManyVideos = false)
                                        } else {
                                            val claimed = context.contentResolver.getType(uri)
                                                ?: content.clipMetadata.clipDescription.filterMimeTypes("image/*")?.firstOrNull()
                                            val kept = if (claimed == null) Pair(null, "Not a picture") else keepFromKeyboard(context, uri, claimed)
                                            // Why it was refused is said (too large, not a picture); a GIF too big for the
                                            // message is said to go as a still picture (addPickedAttachments).
                                            val attachment = kept.first
                                            if (attachment != null) {
                                                addPickedAttachments(listOf(attachment.uri to attachment.contentType))
                                            } else {
                                                haptics.reject()
                                                showToastAtBottom(kept.second ?: "Not a picture")
                                            }
                                        }
                                    }
                                    uri != null
                                }
                            } else content
                        }
                    }
                    BasicTextField(
                        state = state,
                        inputTransformation = mentionDeleter,
                        outputTransformation = markupOutput,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = LocalContentColor.current),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        // The field named by its hint for TalkBack and tests while it is empty; a contentDescription
                        // replaces what TalkBack reads of a text field, so once something is typed it is dropped and
                        // TalkBack reads the text (https://developer.android.com/develop/ui/compose/accessibility/key-steps).
                        modifier = Modifier.fillMaxWidth().widthIn(min = 40.dp).focusRequester(mComposeEditText)
                            .then(if (text.isEmpty()) Modifier.semantics { contentDescription = hint } else Modifier)
                            .contentReceiver(receiveImages)
                    )
                }
                // quick_attachment_toggle: its buttons' 24 dp icons end 16 dp before the bubble's end (layout_marginEnd),
                // here each in its 48 dp target, so 4 dp. Nothing under them: the one line field (15 dp, the line, 15 dp)
                // is 48 dp at the default text size, so the targets fill its height and never grow it.
                if (inField) Row(Modifier.padding(end = 4.dp)) {
                    // Aa: the styles, shown or put away.
                    if (styleToggle) PressedIconTap(
                        icon = AppIcons.TextFormat,
                        label = "Text styles",
                        tint = if (formatting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                    ) {
                        haptics.tick()
                        formatting = !formatting
                    }
                    // quick_camera_toggle's place: the camera while nothing is written, Send later's clock once words are,
                    // one turning into the other with Send's own icon (mic and Send), the clock's pop as it had over Send
                    // (MotionScheme.expressive()'s fastSpatialSpec).
                    AnimatedContent(
                        if (quickCamera) AppIcons.PhotoCamera else if (laterReady) AppIcons.Schedule else null,
                        transitionSpec = {
                            (scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec())) togetherWith
                                (scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) using
                                SizeTransform(sizeAnimationSpec = { _, _ -> motion.fastSpatialSpec() })
                        },
                        label = "in field"
                    ) { icon ->
                        // The camera: what the + arc's Camera tile does.
                        if (icon == AppIcons.PhotoCamera) PressedIconTap(icon = icon, label = "Camera", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier) {
                            haptics.tick()
                            arcOpen = false
                            pickDrop.value?.invoke(Drop.CAMERA)
                        }
                        // Send later: the kit's ChoiceDialog through TimeChoice, as Send held offers it.
                        if (icon == AppIcons.Schedule) PressedIconTap(icon = icon, label = "Send later", tint = MaterialTheme.colorScheme.primary, modifier = Modifier) {
                            haptics.tick()
                            sendLater()
                        }
                    }
                }
              }
              }
            }
        }
        val sendSlot: @Composable RowScope.() -> Unit = {
            // With nothing written, Send is a microphone: held, it records.
            val micMode = !canSend && editing == null && (take == null || take?.locked == false)
            val density = androidx.compose.ui.platform.LocalDensity.current
            val cancelAt = with(density) { 110.dp.toPx() }
            val lockAt = with(density) { 90.dp.toPx() }
            // A tap sends; held, Send offers to send later.
            fun send() {
                // A locked take: Send is its release (one too short says how to record).
                if (take != null) {
                    recordingHandler.onRecordReleased()
                    return
                }
                if (!canSend) return
                if (editing != null) {
                    haptics.done()
                    onEdit(text)
                    state.setTextAndPlaceCursorAtEnd(before)
                    return
                }
                val sub = sims.getOrNull(simIndex)?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                // An effect chosen from the + goes with these words.
                val effect = armed
                if (effect != null && onSendEffect != null) {
                    haptics.done()
                    onSendEffect(text, sub, effect, attachments)
                    state.clearText()
                    attachments = emptyList()
                    armed = null
                    return
                }
                if (onSend(text, sub, attachments)) {
                    haptics.done()
                    state.clearText()
                    attachments = emptyList()
                } else {
                    haptics.reject()
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // The SMS counter, once the message is more than one SMS or nearly so, in Send's own column as AOSP Messaging
            // keeps its indicator in the send button's column (compose_message_view.xml: mms_indicator under
            // send_message_button), here above Send, never a row of its own. Compose's layout modifier measures it and
            // reports no size (its layout(width, height) at 0), then places it above Send and centred on it (placeRelative
            // mirrors it right to left): from 140 characters the field is several lines tall, so it lies in the height the
            // row already has; a shorter row lets it rise over the conversation, never changing the composer's height. As
            // wide as Send, or as its longest word when wider (the Text's minIntrinsicWidth), so its words wrap between
            // them and none is broken.
            // https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/res/layout/compose_message_view.xml
            // https://developer.android.com/develop/ui/compose/layouts/custom
            // https://developer.android.com/develop/ui/compose/layouts/intrinsic-measurements
            length?.let { (parts, _, left) ->
                if (parts > 1 || left < 20) {
                    // It does nothing, so no zone: plain text on the page.
                    Text(
                        if (parts > 1) "$parts SMS, $left left" else "$left left",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.layout { measurable, constraints ->
                            val width = maxOf(52.dp.roundToPx(), measurable.minIntrinsicWidth(constraints.maxHeight))
                            val placeable = measurable.measure(Constraints(maxWidth = width))
                            layout(0, 0) {
                                placeable.placeRelative(-placeable.width / 2, -placeable.height - 4.dp.roundToPx())
                            }
                        }
                    )
                }
            }
            // Send later's clock is inside the field at its end (the field's own icons).
            // The finger on the mic: Voice.kt's onTouch (Signal's MicrophoneRecorderView), answered by recordingHandler.
            Box(if (micMode) Modifier.pointerInput(cancelAt, lockAt) {
                onTouch(context, recordingDelegate, recordingHandler, cancelAt, lockAt)
            } else Modifier.pointerInput(text, attachments, canSend, editing, take, laterReady) {
                detectTapGestures(
                    onTap = { send() },
                    // Held: Send later when it is offered (the same as the clock), else nothing, not even a send on letting go.
                    // https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/components/SendButton.kt
                    onLongPress = {
                        if (laterReady) {
                            haptics.firm()
                            sendLater()
                        }
                    }
                )
            }.then(
                // Send is a finger gesture: a screen reader presses it through the semantics' own actions, named.
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/semantics/SemanticsProperties.kt#onClick
                if (micMode) Modifier else Modifier.semantics(mergeDescendants = true) {
                    role = androidx.compose.ui.semantics.Role.Button
                    onClick("Send") {
                        send()
                        true
                    }
                    if (laterReady) onLongClick("Send later") {
                        haptics.firm()
                        sendLater()
                        true
                    }
                }
            )) {
            // While recording, the lock waits above the mic; slid up to, it frees the hand.
            if (take != null && take?.locked == false) {
                // Signal's lock_drop_target: a pill 40 x 64 dp, the lock at its top, a chevron up under it, both in the
                // secondary tint (signal_icon_tint_secondary).
                // https://github.com/signalapp/Signal-Android/blob/main/app/src/main/res/layout/microphone_recorder_view.xml
                // Its middle sits at the mic's middle plus the mic's grown half height (26 dp * scale), a gap of
                // 12 dp and the pill's half height (32 dp) above it; it rises with the finger.
                FloatingPane(shape = ShapeDefaults.ExtraLarge, modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer { translationY = -(26.dp * micScale + 12.dp + 32.dp).toPx() + rise * 0.6f }
                    .size(40.dp, 64.dp)) {
                    Column(
                        Modifier.size(40.dp, 64.dp).semantics { contentDescription = "Slide up to lock" },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(AppIcons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp).size(24.dp))
                        Icon(AppIcons.KeyboardArrowUp, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp).size(18.dp))
                    }
                }
            }
            FloatingPane(
                shape = CircleShape,
                accent = canSend || take != null,
                modifier = Modifier.size(52.dp).graphicsLayer {
                    val s = if (micMode) micScale else lift
                    scaleX = s
                    scaleY = s
                }
            ) {
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    val state = when {
                        take?.locked == true || canSend -> 1
                        else -> 0
                    }
                    // Mic and Send turning into each other as Send's lift beside them: fastSpatialSpec and fastEffectsSpec.
                    AnimatedContent(
                        state,
                        transitionSpec = {
                            (scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec())) togetherWith
                                (scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) using
                                SizeTransform(sizeAnimationSpec = { _, _ -> motion.fastSpatialSpec() })
                        },
                        label = "send"
                    ) { ready ->
                        if (ready == 1) Icon(AppIcons.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.primary)
                        else Icon(
                            AppIcons.Mic,
                            contentDescription = "Hold to record a voice message",
                            tint = if (take != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            if (oneHandedMode == OneHandedMode.START) {
                sendSlot()
                fieldSlot()
                simSlot()
                attachSlot()
            } else {
                attachSlot()
                simSlot()
                fieldSlot()
                sendSlot()
            }
        }
    }
}

/**
 * A tap target inside the field's glass at Material's minimum interactive size around its 24 dp icon: Material's
 * Modifier.minimumInteractiveComponentSize (LocalMinimumInteractiveComponentSize, 48 dp; its node lays out at least that
 * and centres the icon), inside the clickable so all of it is the target and it reaches TalkBack at that size; the field
 * keeps its height, the target overlapping its padding (Material's way: the target larger than what is drawn).
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
 * not ported: MinimumInteractiveModifier, MinimumInteractiveModifierNode, updateAlignmentLines (Material's own, called
 * through its modifier as they are), MinimumInteractiveTopAlignmentLine, MinimumInteractiveLeftAlignmentLine (nothing
 * aligns to the icon's drawn edge), LocalMinimumInteractiveComponentEnforcement (deprecated)
 * Transparent, no ripple, no shape; the icon itself shows the press
 * by dimming and shrinking (alpha 0.4, scale 0.88), as a highlighted UIButton dims its icon in iOS.
 * Pressed state: https://developer.android.com/develop/ui/compose/touch-input/user-interactions/handling-interactions
 * (interactionSource.collectIsPressedAsState); the spring as RoundAction (ui/component/RoundAction.kt).
 */
@Composable
private fun PressedIconTap(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // The theme's springs (MotionScheme.expressive()): the dim an effect (fastEffectsSpec), the sink a small spatial move
    // (fastSpatialSpec).
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val dim by animateFloatAsState(if (pressed) 0.4f else 1f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "dim")
    val sink by animateFloatAsState(if (pressed) 0.88f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "sink")
    Box(
        modifier.clickable(
            interactionSource = source,
            indication = null,
            role = androidx.compose.ui.semantics.Role.Button,
            onClickLabel = label,
            onClick = onClick
        ).minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.graphicsLayer {
                alpha = dim.coerceIn(0f, 1f)
                scaleX = sink
                scaleY = sink
            }
        )
    }
}

/**
 * A picture, GIF or sticker the keyboard offers, copied into this app's cache while its read grant lasts (the
 * keyboard's InputContentInfo grant ends with the listener), then sent under the type its bytes prove. The same
 * guards and copy as a picture shared in from another app (MainActivity's share-in code, after AOSP Messaging's
 * ShareIntentActivity, which refuses file:// and takes content:// only): content of another app only, never one of
 * our own providers (https://developer.android.com/privacy-and-security/risks/content-resolver), the real type by
 * MediaCheck.typeFor, and the picture itself is decoded only by the isolated DecoderService when shown. The grant:
 * https://developer.android.com/develop/ui/views/touch-and-input/image-keyboard. The attachment, or why it was refused.
 */
private fun keepFromKeyboard(context: android.content.Context, uri: android.net.Uri, claimed: String): Pair<Attachment?, String?> = runCatching {
    if (uri.scheme != android.content.ContentResolver.SCHEME_CONTENT) return@runCatching Pair(null, "Could not read this picture")
    val owner = context.packageManager.resolveContentProvider(uri.authority ?: return@runCatching Pair(null, "Could not read this picture"), 0)?.packageName
    if (owner == null || owner == context.packageName) return@runCatching Pair(null, "Could not read this picture")
    val dir = java.io.File(context.cacheDir, "keyboard-in").apply { mkdirs() }
    val file = java.io.File(dir, "kb-${System.nanoTime()}")
    var kept = 0L
    var tooLarge = false
    val copied = context.contentResolver.openInputStream(uri)?.use { input ->
        file.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                kept += n
                // Copied on the main thread inside the grant: a keyboard's GIF is small, more than this is dropped.
                if (kept > 16L * 1024 * 1024) {
                    tooLarge = true
                    return@use false
                }
                out.write(buffer, 0, n)
            }
            true
        }
    } ?: false
    if (!copied) {
        file.delete()
        return@runCatching Pair(null, if (tooLarge) "Too large to send" else "Could not read this picture")
    }
    val copy = android.net.Uri.fromFile(file)
    val type = com.yaz.sms.core.security.MediaCheck.typeFor(context, copy, claimed)
    // The bytes are not a picture whatever the keyboard claims: not kept.
    if (!type.startsWith("image/")) {
        file.delete()
        return@runCatching Pair(null, "Not a picture")
    }
    Pair(Attachment(copy, type), null)
}.getOrElse { Pair(null, "Could not read this picture") }

/** The SIMs in use, when the phone may be asked; one or none otherwise. */
/**
 * The place among the SIMs a composer starts on: the conversation's self participant ([selfId], the SIM last picked in
 * it, else [subId] of its last message), else the default self participant. One SIM: that one.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-24.0/src/com/android/messaging/datamodel/data/ConversationData.java#getDefaultSelfParticipant
 */
internal fun getDefaultSelfParticipant(mSelfParticipantsData: List<Int>, selfId: Int?, subId: Int?, defaultSubId: Int): Int {
    fun getSelfParticipantById(selfId: Int?): Int? = mSelfParticipantsData.indexOf(selfId).takeIf { it >= 0 }
    return getSelfParticipantById(selfId) ?: getSelfParticipantById(subId) ?: getSelfParticipantById(defaultSubId) ?: 0
}

private fun activeSims(context: android.content.Context): List<SubscriptionInfo> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
    return runCatching { context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList.orEmpty() }.getOrDefault(emptyList())
}

/** The card of a picked contact, read from Android's contacts: its address, or null. */
private fun contactCard(context: android.content.Context, picked: android.net.Uri): android.net.Uri? = runCatching {
    context.contentResolver.query(picked, arrayOf(android.provider.ContactsContract.Contacts.LOOKUP_KEY), null, null, null)?.use { c ->
        if (c.moveToFirst()) android.net.Uri.withAppendedPath(android.provider.ContactsContract.Contacts.CONTENT_VCARD_URI, c.getString(0)) else null
    }
}.getOrNull()

/**
 * [text] where a mention was cut at [at] (just after the kept @): what follows must start on a whole character,
 * so the half of a surrogate pair or the combining marks and joiners that belonged to the cut part go too.
 * Signal's MentionDeleter replaces the whole span range with the @ alone
 * (https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/components/mention/MentionDeleter.java);
 * the boundary test is Android's BreakIterator (https://developer.android.com/reference/java/text/BreakIterator).
 */
private fun onWholeCharacters(text: String, at: Int): String {
    if (at !in 0 until text.length) return text
    val boundaries = java.text.BreakIterator.getCharacterInstance().apply { setText(text) }
    var end = at
    while (end < text.length && (text[end].isLowSurrogate() || !boundaries.isBoundary(end))) end++
    return if (end == at) text else text.removeRange(at, end)
}

// What goes with the text and the effect armed are saved with the screen (Compose's listSaver recipe): each
// attachment as its Uri and type, the effect by its name.
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/runtime/runtime-saveable/src/commonMain/kotlin/androidx/compose/runtime/saveable/ListSaver.kt#listSaver
private val AttachmentsSaver: Saver<List<Attachment>, Any> = listSaver<List<Attachment>, String>(
    save = { attachments -> attachments.flatMap { listOf(it.uri.toString(), it.contentType) } },
    restore = { saved -> saved.chunked(2).map { (uri, type) -> Attachment(Uri.parse(uri), type) } }
)

private val EffectSaver: Saver<com.yaz.sms.core.sms.Effects.Effect?, String> = Saver(
    save = { it?.name },
    restore = { name -> com.yaz.sms.core.sms.Effects.Effect.entries.firstOrNull { it.name == name } }
)

// A photo taken with the camera app: Element X's fixed temporary file (cacheDir/camera/photo.jpg under the
// FileProvider's camera/ path), its Uri recomputed the same way after the screen was recreated, and the pending
// state saved with the screen so the result still finds its way back.
// https://raw.githubusercontent.com/element-hq/element-x-android/develop/libraries/mediapickers/impl/src/main/kotlin/io/element/android/libraries/mediapickers/impl/DefaultPickerProvider.kt#registerCameraPhotoPicker
// not ported: the LocalInspectionMode branch with NoOpPickerLauncher (the composer is not drawn in a preview)
// not ported: rememberPickerLauncher (the launcher is made here with rememberLauncherForActivityResult)
class CameraPhotoPicker(
    private val launcher: ManagedActivityResultLauncher<Uri, Boolean>,
    private val tmpFile: File,
    private val tmpFileUri: Uri,
    private val pending: MutableState<Boolean>
) {
    /** Opens the camera app for the fixed file; ActivityNotFoundException and SecurityException are the caller's to tell. */
    fun launch() {
        tmpFile.delete()
        pending.value = true
        try {
            launcher.launch(tmpFileUri)
        } catch (e: RuntimeException) {
            pending.value = false
            throw e
        }
    }
}

@Composable
private fun registerCameraPhotoPicker(onResult: (Uri?) -> Unit): CameraPhotoPicker {
    val context = LocalContext.current
    val tmpFile = remember { getTemporaryFile(context, "photo.jpg") }
    val tmpFileUri = remember(tmpFile) { getTemporaryUri(context, tmpFile) }
    val pending = rememberSaveable { mutableStateOf(false) }
    val managedLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val wasPending = pending.value
        pending.value = false
        onResult(if (success && wasPending) tmpFileUri else null)
    }
    return remember(managedLauncher, tmpFile, tmpFileUri) { CameraPhotoPicker(managedLauncher, tmpFile, tmpFileUri, pending) }
}

private fun getTemporaryFile(context: Context, filename: String): File {
    return File(File(context.cacheDir, "camera").apply { mkdirs() }, filename)
}

private fun getTemporaryUri(context: Context, file: File): Uri {
    val authority = "${context.packageName}.mms"
    return FileProvider.getUriForFile(context, authority, file)
}

/** The photo just taken, copied from the fixed file to a name of its own, so a second photo does not overwrite the first. */
private fun keepPhoto(context: Context): Attachment? = runCatching {
    val tmpFile = getTemporaryFile(context, "photo.jpg")
    if (tmpFile.length() <= 0L) return@runCatching null
    val photo = getTemporaryFile(context, "${System.currentTimeMillis()}.jpg")
    tmpFile.copyTo(photo, overwrite = true)
    tmpFile.delete()
    val photoUri = getTemporaryUri(context, photo)
    Attachment(photoUri, MediaCheck.typeFor(context, photoUri, "image/jpeg"))
}.getOrNull()

// What a chip says under its icon: a file's name and size from its provider (Android's recipe "Retrieve information
// about a file": the OpenableColumns of a query), a contact's name from the contacts by the lookup key its card Uri ends with.
// https://developer.android.com/training/secure-file-sharing/retrieve-info
// https://developer.android.com/training/contacts-provider/retrieve-names
private fun returnCursor(context: Context, uri: Uri): Pair<String?, Long> = runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { returnCursor ->
        val nameIndex = returnCursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIndex = returnCursor.getColumnIndex(OpenableColumns.SIZE)
        returnCursor.moveToFirst()
        val name = if (nameIndex >= 0) returnCursor.getString(nameIndex) else null
        val size = if (sizeIndex >= 0 && !returnCursor.isNull(sizeIndex)) returnCursor.getLong(sizeIndex) else 0L
        name to size
    }
}.getOrNull() ?: (null to 0L)

private fun returnCursor(context: Context, attachment: Attachment): String? = runCatching {
    val lookupUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, attachment.uri.lastPathSegment ?: return@runCatching null)
    context.contentResolver.query(lookupUri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { returnCursor ->
        returnCursor.moveToFirst()
        returnCursor.getString(0)
    }
}.getOrNull()

@Composable
private fun rememberReturnCursor(attachment: Attachment): State<Pair<String?, Long>?> {
    val context = LocalContext.current
    return produceState<Pair<String?, Long>?>(null, attachment) {
        value = withContext(Dispatchers.IO) {
            if (attachment.contentType.contains("vcard")) returnCursor(context, attachment) to 0L else returnCursor(context, attachment.uri)
        }
    }
}

/** The text being written with its styles shown and their marks faint, the marks kept in place. */
private fun markupHint(
    text: String,
    faint: androidx.compose.ui.graphics.Color,
    mention: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    names: List<String> = emptyList()
): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        // A member named: the @ and the name stand out, the way Signal draws a mention in the field
        // (components/mention/MentionRendererDelegate), here by colour and weight.
        if (names.isNotEmpty() && mention != androidx.compose.ui.graphics.Color.Unspecified) {
            com.yaz.sms.core.chat.Mentions.find(text, names).forEach {
                addStyle(
                    androidx.compose.ui.text.SpanStyle(color = mention, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, background = mention.copy(alpha = 0.14f)),
                    it.start, it.end
                )
            }
        }
        val marks = Regex("(?<![\\p{L}\\p{N}])(__|[*_~])(?=\\S)(.+?)(?<=\\S)\\1(?![\\p{L}\\p{N}])")
        marks.findAll(text).forEach { m ->
            val mark = m.groupValues[1]
            val style = when (mark) {
                "*" -> androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                "_" -> androidx.compose.ui.text.SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                "__" -> androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                else -> androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
            }
            val inner = m.groups[2]!!.range
            addStyle(style, inner.first, inner.last + 1)
            addStyle(androidx.compose.ui.text.SpanStyle(color = faint), m.range.first, m.range.first + mark.length)
            addStyle(androidx.compose.ui.text.SpanStyle(color = faint), m.range.last + 1 - mark.length, m.range.last + 1)
        }
    }
