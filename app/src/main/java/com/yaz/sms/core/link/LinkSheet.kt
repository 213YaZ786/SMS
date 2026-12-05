package com.yaz.sms.core.link

import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.DialogPane
import com.yaz.sms.ui.component.QuietButton
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.component.rememberGroupLabelSize
import com.yaz.sms.ui.component.rememberHaptics
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.blend.Blend
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch

/**
 * What a link tap shows before anything opens (the intermediary of URLCheck, whose idea it is:
 * https://github.com/TrianguloY/URLCheck, CC BY 4.0, ClearURLs rules LGPL-3.0 by
 * https://github.com/ClearURLs/Rules): the host in large type with its registrable domain in bold
 * (PublicSuffix), what the address may be hiding ([LinkWarnings]), the address cleaned of
 * tracking and detours ([LinkCleaner], [ClearUrls]) to read, select and copy, then Open, Copy,
 * Share and Cancel. Open is the one filled button and opens the cleaned address through [onOpen],
 * the app's own way out (the readers' SafeUriHandler.openOut, SMS's view intent).
 *
 * A link of one of our readers' sites ([OurReaders]: x.com, bsky.app, linkedin.com, reddit.com) is
 * offered to that reader first: "Open in Yiḍ", filled, when the reader is installed and ours (Open
 * then stays, unfilled), else one line "Yiḍ reads this" with Install, which opens the reader's page
 * in Store; nothing when Store is missing, nor in the reader itself.
 *
 * [expand], when the app has a way to ask a site where its link leads, adds Expand: it follows
 * the redirects on a tap and shows the address they end at (the shortener is contacted, nobody
 * else). Built as the dialogs of the base are: Dialog with DialogPane
 * (https://developer.android.com/develop/ui/compose/components/dialog) and the pane's glass buttons.
 * [extraWarnings] are the app's own findings, listed with the shared ones.
 *
 * Shared across the apps of this base: edit Modules/shared, then run sync.sh.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkSheet(
    url: String,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    extraWarnings: List<LinkWarnings.Warning> = emptyList(),
    expand: (suspend (String) -> LinkExpansion)? = null
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    // The address on show: the one given, then where Expand found it leads.
    var shown by remember(url) { mutableStateOf(url) }
    var expanding by remember(url) { mutableStateOf(false) }
    // What the last Expand could not give: the site says nothing more, or could not be reached.
    var expandLine by remember(url) { mutableStateOf<String?>(null) }
    // The site gave no address: the same answer would come again, so Expand leaves (Unreached keeps it, a retry).
    var expandStays by remember(url) { mutableStateOf(false) }
    val clean = remember(shown) { LinkCleaner.clean(shown) }
    val found = remember(shown) { ClearUrls.inspect(shown) }
    val host = remember(clean) { LinkWarnings.host(clean) }
    // Our reader of the link's site, never the app showing the sheet: its package when installed and ours, else the
    // intent of its page in Store (null without Store).
    val reader = remember(clean) { OurReaders.readerFor(clean)?.takeUnless { OurReaders.isThisApp(context, it) } }
    val readerPackage = remember(reader) { reader?.let { OurReaders.installedPackage(context, it) } }
    val storePage = remember(reader, readerPackage) {
        if (reader != null && readerPackage == null) OurReaders.storePage(context, reader.packageName) else null
    }
    val warnings = remember(clean, found, extraWarnings) {
        val notes = ArrayList<LinkWarnings.Warning>()
        // What the cleaning took off, said once.
        if (clean != shown.trim()) {
            val detour = LinkWarnings.host(shown)?.encoded != host?.encoded
            notes += LinkWarnings.Warning(
                LinkWarnings.Kind.OTHER, LinkWarnings.Level.NOTE,
                if (detour) "A detour was removed" else "Tracking was removed"
            )
        }
        (extraWarnings + LinkWarnings.of(clean, found) + notes).distinctBy { it.label }
            .sortedByDescending { it.level.ordinal }
    }

    Dialog(onDismissRequest = onDismiss) {
        // The pane is the window's whole content: framed as ZoneAlertDialog's (24 dp from each side, a tap there closes
        // the sheet, 560 dp at most), centred by the window's DialogLayout (internalOnLayout), the screen blurred behind.
        // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui/src/androidMain/kotlin/androidx/compose/ui/window/AndroidDialog.android.kt#DialogLayout
        // not ported: updateProperties, internalOnMeasure, getMaxDialogHeightExcludingInsets, internalOnLayout, setContent (the dialog's window, Compose's own)
        // not ported: onApplyWindowInsets, insetValue, onStart, onProgress, Content, isInsideContent (the window's insets, composition and touch, Compose's own)
        DialogPane(onDismissRequest = onDismiss) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val domain = MaterialTheme.colorScheme.onSurface
                val subdomain = MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    buildAnnotatedString {
                        if (host == null) append(clean)
                        else {
                            withStyle(SpanStyle(color = subdomain, fontWeight = FontWeight.Normal)) { append(host.subdomain) }
                            withStyle(SpanStyle(color = domain, fontWeight = FontWeight.Bold)) { append(host.domain) }
                        }
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                warnings.forEach { warning ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.padding(top = 7.dp).size(10.dp).background(levelColor(warning.level), CircleShape)
                        )
                        Text(
                            warning.label,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
                // Inside the pane: Material 3's Large. The address is centred too, as a wrapped
                // address keeps full lines of one width and only the last one is short.
                ZoneSurface(shape = androidx.compose.material3.ShapeDefaults.Large, modifier = Modifier.fillMaxWidth()) {
                    SelectionContainer {
                        Text(
                            clean,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
                expandLine?.let { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                // Our reader, as URLCheck's updateSpinner names its Open button after the first app that takes the
                // link (here the reader of the link's site, once installed and ours); missing, its page in Store.
                // https://github.com/TrianguloY/URLCheck/blob/master/app/src/main/java/com/trianguloy/urlchecker/modules/list/OpenModule.java#updateSpinner
                // not ported: the other apps' popup menu, the referrer and rejected filters, lastOpened's sort, the icon
                // (one reader per site; the browser's Open below stays the way to any other app)
                // The reader missing, Store there: one line, a label on the page and its Install button, wrapping under
                // each other when the text is large, as a FlowRow of Compose's flow layouts.
                // https://developer.android.com/develop/ui/compose/layouts/flow
                if (reader != null && storePage != null) {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${reader.name} reads this",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        QuietButton(onClick = {
                            onDismiss()
                            runCatching { context.startActivity(storePage) }
                        }) {
                            Text("Install", textAlign = TextAlign.Center)
                        }
                    }
                }
                // The reader installed and ours: its button comes first and is the filled one.
                if (reader != null && readerPackage != null) {
                    LinkButtons(
                        listOf(
                            LinkAction("Open in ${reader.name}", main = true) {
                                haptics.firm()
                                onDismiss()
                                // A reader that cannot take this link after all leaves it to the app's own way out.
                                runCatching { context.startActivity(openUrl(clean, readerPackage)) }.onFailure { onOpen(clean) }
                            }
                        )
                    )
                }
                LinkButtons(
                    buildList {
                        add(LinkAction("Copy") {
                            haptics.tick()
                            copy(context, clean)
                        })
                        add(LinkAction("Share") {
                            haptics.tick()
                            share(context, clean)
                        })
                        // Expand only while the address on show is a known shortener's: it leaves once the address lands elsewhere.
                        if (expand != null && host != null && !expandStays && Shorteners.isShortener(host.encoded)) {
                            // "Expanding" is the longer label: the buttons are measured on it, so they do not move.
                            add(LinkAction(if (expanding) "Expanding" else "Expand", measureAs = "Expanding", enabled = !expanding) {
                                haptics.tick()
                                expanding = true
                                expandLine = null
                                scope.launch {
                                    val answer = expand(clean)
                                    expanding = false
                                    when (answer) {
                                        is LinkExpansion.Lands -> shown = answer.url
                                        is LinkExpansion.Stays -> {
                                            expandStays = true
                                            expandLine = "${host.encoded} gives no address"
                                        }
                                        LinkExpansion.Unreached -> expandLine = "${host.encoded} could not be reached"
                                    }
                                }
                            })
                        }
                    }
                )
                LinkButtons(
                    listOf(
                        LinkAction("Cancel", onClick = onDismiss),
                        // The browser's Open: filled unless our reader's button above is.
                        LinkAction("Open", main = readerPackage == null) {
                            haptics.firm()
                            onDismiss()
                            onOpen(clean)
                        }
                    )
                )
            }
        }
    }
}

/**
 * The link for our reader [packageName]: URLCheck's OpenDialog.openUrl, a new VIEW intent of the address given to one
 * package, with the flags it applies (Flags.applyGlobalFlags, here FLAG_ACTIVITY_NEW_TASK, as the sheet may sit over any
 * context). Nothing else rides on it: no extra, no grant, no component.
 * https://github.com/TrianguloY/URLCheck/blob/master/app/src/main/java/com/trianguloy/urlchecker/modules/list/OpenModule.java#openUrl
 * not ported: the original VIEW intent kept, the chosen component, cTabs, incognito, rejectionDetector, lastOpened and
 * closeOpenPref (URLCheck's own options; the sheet has one reader per site and closes itself)
 */
internal fun openUrl(url: String, packageName: String): Intent {
    // replace with new VIEW intent
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    intent.setPackage(packageName)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return intent
}

/**
 * What a site answered to Expand (RedirectResolver.expand): where the link ends, nothing more, or no answer.
 * Taken from LinkSheet's own state (shown, nothingMore), the three outcomes of its Expand told apart:
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/core/link/LinkSheet.kt#LinkSheet
 */
sealed interface LinkExpansion {
    /** The chain of redirects ended at [url]. */
    data class Lands(val url: String) : LinkExpansion

    /** The first answer was no redirect (its [status]): the site gives no other address. */
    data class Stays(val status: Int) : LinkExpansion

    /** Network down, host refused, no Location, or too many hops. */
    data object Unreached : LinkExpansion
}

/** One button of [LinkButtons]; [main] is the one filled button, [measureAs] the label the width is measured on. */
private class LinkAction(
    val label: String,
    val measureAs: String = label,
    val enabled: Boolean = true,
    val main: Boolean = false,
    val onClick: () -> Unit
)

/**
 * A group of buttons that adapts to the language, the font scale and the width, as PersonActions
 * does (Modules' phone kit; the recipe is Compose's flow layouts, FlowRow with maxItemsInEachRow
 * and Modifier.weight(1f).fillMaxRowHeight(), https://developer.android.com/develop/ui/compose/layouts/flow).
 * The least width of a button is measured, not guessed: the widest label on one line plus the
 * button's own padding (TextMeasurer, https://developer.android.com/develop/ui/compose/text/measure-text-layout).
 * Labels that fit on one line share the rows balanced (5 that do not fit in one row make 3 + 2, never
 * 4 + 1); if that leaves a lone button, the widest word sets the width and labels may wrap between
 * words; every label of the group is drawn at one size, the largest at which each longest word fits
 * (rememberGroupLabelSize, the ladder of TextAutoSize.StepBased,
 * https://developer.android.com/develop/ui/compose/text/autosize). Nothing is clipped.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkButtons(actions: List<LinkAction>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val style = MaterialTheme.typography.labelLarge
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val widths = remember(actions.map { it.measureAs }, style, density) {
            val oneLine = actions.maxOf { measurer.measure(it.measureAs, style, softWrap = false, maxLines = 1).size.width }
            val word = actions.maxOf { action ->
                action.measureAs.split(' ').filter { it.isNotEmpty() }
                    .maxOfOrNull { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width } ?: 0
            }
            oneLine to word
        }
        // Button's own horizontal padding, ButtonDefaults.ContentPadding: 24 dp each side.
        val oneLineWidth = with(density) { widths.first.toDp() } + ButtonPadding * 2
        val wordWidth = with(density) { widths.second.toDp() } + ButtonPadding * 2
        val available = maxWidth
        fun perRowFor(width: Dp): Int {
            val fit = ((available + ButtonSpace) / (width + ButtonSpace)).toInt().coerceAtLeast(1)
            val lines = (actions.size + fit - 1) / fit
            return (actions.size + lines - 1) / lines
        }
        fun lone(perRow: Int) = actions.size > perRow && actions.size % perRow == 1
        val perOneLine = perRowFor(oneLineWidth)
        val wrapped = lone(perOneLine) && !lone(perRowFor(wordWidth))
        val perRow = if (wrapped) perRowFor(wordWidth) else perOneLine
        val minWidth = if (wrapped) wordWidth else oneLineWidth
        // One size for every label of the group, computed once from the width the balanced rows give a button
        // (rememberGroupLabelSize, ui/component/GroupLabelSize.kt: the ladder of TextAutoSize.StepBased asked of the whole group).
        val inRow = minOf(perRow, actions.size)
        val buttonWidth = maxOf(minOf(minWidth, available), (available - ButtonSpace * (inRow - 1)) / inRow)
        val labelSize = rememberGroupLabelSize(actions.flatMap { listOf(it.label, it.measureAs) }, style, buttonWidth - ButtonPadding * 2)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonSpace),
            verticalArrangement = Arrangement.spacedBy(ButtonSpace),
            maxItemsInEachRow = perRow
        ) {
            actions.forEach { action ->
                val modifier = Modifier.weight(1f).fillMaxRowHeight().widthIn(min = minOf(minWidth, available))
                val label: @Composable RowScope.() -> Unit = {
                    val text = LocalTextStyle.current
                    // Words wrap between themselves; no autosize of its own, the group's size is the one.
                    BasicText(
                        action.label,
                        style = text.copy(color = LocalContentColor.current, textAlign = TextAlign.Center, fontSize = labelSize)
                    )
                }
                if (action.main) {
                    BoldButton(onClick = action.onClick, filled = true, enabled = action.enabled, modifier = modifier, content = label)
                } else {
                    QuietButton(onClick = action.onClick, enabled = action.enabled, modifier = modifier, content = label)
                }
            }
        }
    }
}

private val ButtonPadding = 24.dp
private val ButtonSpace = 8.dp

/** The tone of a warning: red for danger, a warm red for caution (as SMS's links), quiet for a note. */
// Blend.harmonize: the design colour's hue moved toward the source colour's, through the materialkolor
// port of https://github.com/material-foundation/material-color-utilities/blob/main/java/blend/Blend.java#harmonize
// As MaterialColors.harmonizeWithPrimary, the call below gives colorScheme.primary as the source colour.
private fun harmonize(designColor: Color, sourceColor: Color): Color =
    Color(Blend.harmonize(designColor.toArgb(), sourceColor.toArgb()))

@Composable
private fun levelColor(level: LinkWarnings.Level): Color = when (level) {
    LinkWarnings.Level.DANGER -> MaterialTheme.colorScheme.error
    LinkWarnings.Level.CAUTION -> harmonize(lerp(MaterialTheme.colorScheme.error, Color(0xFFE8890C), 0.4f), MaterialTheme.colorScheme.primary)
    LinkWarnings.Level.NOTE -> MaterialTheme.colorScheme.outline
}

/**
 * The address to the clipboard. From Android 13 the system confirms it itself, before that a toast
 * does (https://developer.android.com/develop/ui/views/touch-and-input/copy-paste#duplicate-notifications).
 */
private fun copy(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Link", text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

/** The address to Android's share sheet (https://developer.android.com/training/sharing/send). */
private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
