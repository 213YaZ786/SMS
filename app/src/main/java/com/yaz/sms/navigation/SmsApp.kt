package com.yaz.sms.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.draggable2D
import androidx.compose.foundation.gestures.rememberDraggable2DState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yaz.sms.BuildConfig
import com.yaz.sms.core.sms.OpenRequests
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.feature.compose.NewMessageScreen
import com.yaz.sms.feature.conversations.ConversationsScreen
import com.yaz.sms.feature.main.WelcomeScreen
import com.yaz.sms.feature.settings.SettingsScreen
import com.yaz.sms.feature.thread.ThreadScreen
import com.yaz.sms.ui.component.EmptyZone
import com.yaz.sms.ui.component.LocalDockPadding
import com.yaz.sms.ui.component.SIGN_CONTRAST
import com.yaz.sms.ui.component.UpdatePrompt
import com.yaz.sms.ui.component.readableOver
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.component.washedGround
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.LocalGlassBackdrop
import com.yaz.sms.ui.glass.ElevationTokens
import com.yaz.sms.ui.glass.glassFloating
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.component.StartRevealOverlay
import com.yaz.sms.ui.component.StartRevealState
import com.yaz.sms.ui.component.startRevealHole
import com.yaz.sms.ui.glass.glassSource
import com.yaz.sms.ui.glass.rememberGlassBackdrop
import com.yaz.sms.ui.icon.AppIcons
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun SmsApp() {
    val navController = rememberNavController()
    // The only owner of the window insets: screens below draw under the bars
    // and take them as padding themselves. Transparent, because the page's
    // ground with its ambient light is painted once under the whole app.
    // The scaffold's padding stays unused: the insets are only the screens' own, and using it would move every page.
    @Suppress("UnusedMaterial3ScaffoldPaddingParameter")
    Scaffold(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) { _ ->
        // From 840 dp (Material's expanded width class) the list and the open conversation stand side by side:
        // Contacts' ContactsApp.kt Main (BoxWithConstraints, wide = maxWidth >= 840.dp), after Android's
        // list-detail canonical layout
        // https://developer.android.com/develop/ui/compose/layouts/adaptive/list-detail
        BoxWithConstraints(Modifier.fillMaxSize()) {
            SmsNavHost(navController, wide = WidthClass.of(maxWidth) == WidthClass.EXPANDED)
        }
    }
}

/**
 * The conversation open beside the list on a wide window. [draft] is the text waiting in its composer.
 * Kept across a turn of the screen (rememberSaveable), as Contacts keeps its `picked`.
 */
private data class OpenThread(val threadId: Long?, val address: String, val draft: String)

// rememberSaveable's Saver (androidx compose.runtime.saveable listSaver pattern, the official recipe
// https://developer.android.com/develop/ui/compose/state-saving#listsaver) for a nullable open conversation.
private val OpenThreadSaver: Saver<OpenThread?, Any> = Saver(
    save = { o -> if (o == null) emptyList<Any>() else listOf(o.threadId ?: -1L, o.address, o.draft) },
    restore = { saved ->
        val v = saved as List<*>
        if (v.isEmpty()) null else OpenThread((v[0] as Long).takeIf { it >= 0 }, v[1] as String, v[2] as String)
    }
)

@Composable
private fun SmsNavHost(navController: NavHostController, wide: Boolean) {
    val requests: OpenRequests = koinInject()
    val pending by requests.pending.collectAsState()
    var open by rememberSaveable(stateSaver = OpenThreadSaver) { mutableStateOf<OpenThread?>(null) }
    val wideNow by rememberUpdatedState(wide)

    // The window turns wide or narrow: the open conversation goes with it. Wide, a conversation page (the
    // THREAD route) moves into the pane; narrow, the pane's conversation becomes the THREAD route, on top of
    // the list. Android's list-detail keeps the selected item across such a change, the same behaviour by hand.
    val current by navController.currentBackStackEntryAsState()
    val currentRoute = current?.destination?.route
    LaunchedEffect(wide, currentRoute) {
        val entry = current ?: return@LaunchedEffect
        val there = open
        if (wide && currentRoute == Routes.THREAD) {
            open = OpenThread(
                entry.arguments?.getLong("t")?.takeIf { it >= 0 },
                entry.arguments?.getString("a").orEmpty(),
                ""
            )
            navController.popBackStack()
        } else if (!wide && there != null && currentRoute == Routes.MAIN) {
            open = null
            navController.navigate(Routes.thread(there.threadId, there.address))
        }
    }

    // A notification or another app asked for a conversation.
    LaunchedEffect(pending) {
        val asked = pending ?: return@LaunchedEffect
        requests.consume()
        // Wide: the conversation opens in the pane, any other screen (Settings, New message) closed first.
        if (wideNow && (asked.threadId != null || asked.address != null)) {
            val shown = open
            if (asked.message == null || asked.threadId == null || shown?.threadId != asked.threadId) {
                navController.popBackStack(Routes.MAIN, inclusive = false)
                open = OpenThread(asked.threadId, asked.address.orEmpty(), asked.text.orEmpty())
            }
            if (asked.message != null && asked.threadId != null) {
                requests.showIn.value = asked.threadId
                requests.showMessage.value = asked.message
            }
            return@LaunchedEffect
        }
        // A message of the conversation already on screen (SHOW_MESSAGE): no second screen, the one shown scrolls to it
        // and lights it (the one leaving would take the request and the new one never see it).
        val here = navController.currentBackStackEntry
        if (asked.message != null && asked.threadId != null && here?.destination?.route == Routes.THREAD && here.arguments?.getLong("t") == asked.threadId) {
            requests.showIn.value = asked.threadId
            requests.showMessage.value = asked.message
            return@LaunchedEffect
        }
        navController.popBackStack(Routes.MAIN, inclusive = false)
        if (asked.threadId == null && asked.address == null) {
            navController.navigate(Routes.new(asked.text))
        } else {
            navController.navigate(Routes.thread(asked.threadId, asked.address, asked.text))
            // A sister app's message to show (SHOW_MESSAGE): handed to the conversation just opened.
            if (asked.message != null && asked.threadId != null) {
                requests.showIn.value = asked.threadId
                requests.showMessage.value = asked.message
            }
        }
    }

    // A chat invite from outside: the question, then the new conversation.
    val invite by requests.invite.collectAsState()
    invite?.let { link ->
        com.yaz.sms.feature.compose.JoinQuestion(link, onDismiss = { requests.invite.value = null }) { address ->
            requests.invite.value = null
            requests.open(com.yaz.sms.core.sms.OpenRequest(null, address, null))
        }
    }

    // The theme's expressive springs: the scale on its spatial spec, the fade on its effects spec (Suite U19), as
    // Contacts' ContactsApp.kt and Dialer's NavHost.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    // not ported: standard (the theme gives MotionScheme.expressive()), the specs' spring values (read from the theme)
    val motion = MaterialTheme.motionScheme
    NavHost(
        navController = navController,
        startDestination = Routes.MAIN,
        // Opening scales up from slightly small, going back scales down, at Material's fade through start scale.
        // https://raw.githubusercontent.com/material-components/material-components-android/master/lib/java/com/google/android/material/transition/MaterialFadeThrough.java#DEFAULT_START_SCALE
        enterTransition = { scaleIn(initialScale = 0.92f, animationSpec = motion.defaultSpatialSpec()) + fadeIn(animationSpec = motion.defaultEffectsSpec()) },
        exitTransition = { fadeOut(animationSpec = motion.defaultEffectsSpec()) },
        popEnterTransition = { fadeIn(animationSpec = motion.defaultEffectsSpec()) },
        popExitTransition = { scaleOut(targetScale = 0.92f, animationSpec = motion.defaultSpatialSpec()) + fadeOut(animationSpec = motion.defaultEffectsSpec()) },
        modifier = Modifier.fillMaxSize()
    ) {
        composable(Routes.MAIN) {
            Main(
                wide = wide,
                open = open,
                onClose = { open = null },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                // Wide, a tap sets the conversation beside the list instead of navigating.
                onOpenThread = { thread, address ->
                    if (wide) open = OpenThread(thread, address, "")
                    else navController.navigate(Routes.thread(thread, address))
                },
                onNew = { navController.navigate(Routes.new()) }
            )
        }
        composable(
            Routes.THREAD,
            arguments = listOf(
                navArgument("t") { type = NavType.LongType; defaultValue = -1L },
                navArgument("a") { type = NavType.StringType; defaultValue = "" },
                navArgument("x") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            ReadableScroll {
                ThreadScreen(
                    threadId = entry.arguments?.getLong("t")?.takeIf { it >= 0 },
                    address = entry.arguments?.getString("a").orEmpty(),
                    draft = entry.arguments?.getString("x").orEmpty(),
                    onBack = { navController.popBackStack() }
                )
            }
        }
        composable(
            Routes.NEW,
            arguments = listOf(navArgument("x") { type = NavType.StringType; defaultValue = "" })
        ) { entry ->
            val text = entry.arguments?.getString("x").orEmpty()
            // Media shared from another app belongs to this choice, as AOSP Messaging's
            // ShareIntentActivity holds it: left without a pick (back arrow or gesture), it is dropped.
            var picked by remember { mutableStateOf(false) }
            DisposableEffect(Unit) {
                onDispose {
                    if (!picked) {
                        requests.sharedMedia.value = emptyList()
                        requests.sharedTo.value = null
                    }
                }
            }
            ReadableScroll {
                NewMessageScreen(
                    onBack = { navController.popBackStack() },
                    onPick = { address ->
                        picked = true
                        requests.sharedTo.value = address
                        navController.popBackStack()
                        // Wide, the conversation opens in the pane beside the list.
                        if (wide) open = OpenThread(null, address, text)
                        else navController.navigate(Routes.thread(null, address, text))
                    }
                )
            }
        }
        composable(Routes.SETTINGS) {
            ReadableScroll {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
        }
    }
    // After the NavHost, so it takes the back gesture before the NavHost's
    // predictive pop can.
    PlainBack(navController)
}

/** The conversations, the way to a new message floating over them, the first launch page until closed. */
@Composable
private fun Main(wide: Boolean, open: OpenThread?, onClose: () -> Unit, onOpenSettings: () -> Unit, onOpenThread: (Long, String) -> Unit, onNew: () -> Unit) {
    val store: SettingsStore = koinInject()
    var showWelcome by rememberSaveable { mutableStateOf(!store.current.welcomeSeen) }
    val settings by store.settings.collectAsState()
    // Settings > Guide asks for the welcome pages again, then the show (as Dialer's DialerApp).
    // Opened again from Settings once it was closed: the button reads Done (Language's `reopened`, read on entry,
    // since closing the first guide sets welcomeSeen while the screen is still leaving).
    var reopened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(settings.welcomeSeen) {
        if (!settings.welcomeSeen) {
            if (!showWelcome) reopened = true
            showWelcome = true
        }
    }
    // The update installs when the user leaves the app, never during a call, a sending or a voice message.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    if (!showWelcome && !BuildConfig.DEBUG) {
        UpdatePrompt(settings.updates, BuildConfig.VERSION_NAME, busy = { com.yaz.sms.core.update.AppBusy.busy(appContext) })
    }

    val startReveal = remember { StartRevealState() }
    var revealing by remember { mutableStateOf(false) }
    LaunchedEffect(revealing) {
        if (revealing) startReveal.startRipple { revealing = false }
    }

    val look = LocalGlass.current
    val backdrop = rememberGlassBackdrop()
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        // Wide, the back gesture closes the open conversation before it leaves the app (the same
        // BackHandler as PlainBack.kt; registered before the thread's own, which therefore win).
        if (wide) BackHandler(enabled = open != null) { onClose() }
        // The list and the open conversation side by side, 0.42 and 0.58 as Contacts' ContactsApp.kt Main. The
        // list keeps its place in the tree narrow or wide, so a turn of the screen keeps its search and scroll.
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(if (wide) 0.42f else 1f).fillMaxHeight()) {
                // The navigation bar alone: SMS draws no dock, and Frontr gives a dock's height and gap only where a dock
                // is drawn. The list leaves the compose button's room itself (ComposeButtonRoom).
                // https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/FloatingDock.kt#LocalDockPadding
                CompositionLocalProvider(LocalDockPadding provides navigationBar) {
                    Box(Modifier.fillMaxSize().then(if (look != null) Modifier.glassSource(backdrop, look) else Modifier)) {
                        ReadableScroll {
                            ConversationsScreen(
                                onOpenSettings = onOpenSettings,
                                onOpenThread = onOpenThread,
                                openThread = if (wide) open?.threadId else null
                            )
                        }
                    }
                }
                CompositionLocalProvider(LocalGlassBackdrop provides backdrop.takeIf { look != null }) {
                    // SMS's saved place, composeX and composeY (a share of the movement bounds across and down), read into
                    // a snap fraction once and written back from each fraction the button keeps: through a square of
                    // PlaceUnits the ported getSnapFraction and applySnapFraction turn the one into the other, as Frontr's
                    // page hands MovableAction its saved snapFraction and keeps what onSnapFraction gives back.
                    // https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/MovableAction.kt#getSnapFraction
                    // https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/MovableAction.kt#applySnapFraction
                    var composeFraction by remember {
                        val saved = store.current
                        mutableStateOf(
                            if (saved.composeX < 0f) null
                            else getSnapFraction(IntRect(IntOffset((saved.composeX * PlaceUnits).roundToInt(), (saved.composeY * PlaceUnits).roundToInt()), IntSize.Zero), IntRect(0, 0, PlaceUnits, PlaceUnits))
                        )
                    }
                    MovableAction(
                        icon = AppIcons.NewChat,
                        label = "New message",
                        snapFraction = composeFraction,
                        onSnapFraction = { fraction ->
                            composeFraction = fraction
                            val at = applySnapFraction(IntRect(IntOffset.Zero, IntSize.Zero), IntRect(0, 0, PlaceUnits, PlaceUnits), fraction)
                            store.update { it.copy(composeX = at.left / PlaceUnits.toFloat(), composeY = at.top / PlaceUnits.toFloat()) }
                        },
                        onClick = onNew
                    )
                }
            }
            if (wide) Box(Modifier.weight(0.58f).fillMaxHeight()) {
                // The conversation has its own background and glass (ThreadScreen), so it stands outside the
                // list's glass source. Crossfade between the empty pane and the page, as Contacts; a fade of a part of
                // the screen, on the theme's defaultEffectsSpec as the NavHost's fades (MotionScheme.expressive()).
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
                androidx.compose.animation.Crossfade(open, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "pane") { shown ->
                    if (shown == null) EmptyZone(
                        title = "Choose a conversation",
                        message = "It opens here.",
                        icon = AppIcons.Message,
                        modifier = Modifier.fillMaxSize()
                    ) else ReadableScroll {
                        ThreadScreen(
                            threadId = shown.threadId,
                            address = shown.address,
                            draft = shown.draft,
                            onBack = onClose
                        )
                    }
                }
            }
        }
        // The guide stays drawn over the list while the app opens outward from Start, as MTGA's MainTabs holds it.
        // Not saved: a turn of the screen ends the reveal.
        if (showWelcome || revealing) {
            Surface(
                Modifier
                    .fillMaxSize()
                    .then(if (revealing) Modifier.startRevealHole(startReveal) else Modifier)
                    .glassGround(LocalGlass.current, MaterialTheme.colorScheme.background),
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground
            ) {
                Readable {
                    WelcomeScreen(reopened = reopened, onStart = { origin ->
                        showWelcome = false
                        reopened = false
                        store.update { it.copy(welcomeSeen = true) }
                        if (origin != Offset.Unspecified) {
                            startReveal.origin = origin
                            startReveal.currentPlayTime = 0f
                            revealing = true
                        }
                    })
                }
            }
        }
        // The sparkle ripple over the guide and the list, gone with the reveal.
        if (revealing) StartRevealOverlay(startReveal)
    }
}

/**
 * The way to a new message, Frontr's MovableAction: the finger moves it anywhere inside the page's safe area (the bars
 * apart, 16 dp from every edge of the window, whatever its width). Lifted while held (a little larger), on release it
 * glides on the theme's spring to the nearer side, start or end, at the height it was left. Its place is kept as a snap
 * fraction of the movement bounds, so it fits another window size or a turned phone; null is [startFraction], the bottom
 * end corner. A tap calls [onClick]; TalkBack reads [label] and offers [moveLabel] to send it to the other side.
 * SMS draws it as before: its round pane of glass washed with the accent, 64 dp, its own icon, a firm tick on the tap
 * and on the lift, a light one on landing.
 *
 * Its state and drag follow the DraggableSample (offsetPosition updated by the drag's delta, read in the offset
 * lambda), on both axes at once by draggable2D. The offset is placed from the start of the layout direction, so right to
 * left the finger's move across is turned around before it is added.
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/MovableAction.kt#MovableAction
 * not ported: ExtendedAction and extended (SMS's button is the round one), onHeight (the list leaves the button's known
 * room, ComposeButtonRoom), FloatingAction (the kit's 48 dp action: SMS's own 64 dp accent pane is drawn in its place)
 */
@Composable
internal fun MovableAction(
    icon: ImageVector,
    label: String,
    snapFraction: Float?,
    onSnapFraction: (Float) -> Unit,
    onClick: () -> Unit,
    moveLabel: String = "Move to the other side",
    /**
     * Where it starts while the user never moved it (a snap fraction, see [getSnapFraction]); a saved place wins. The
     * first side is the thumb's: the bottom start corner when Left-handed.
     */
    startFraction: Float = if (com.yaz.sms.ui.component.LocalLeftHanded.current) BOTTOM_LEFT else BOTTOM_RIGHT
) {
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val direction = LocalLayoutDirection.current
    var container by remember { mutableStateOf(IntSize.Zero) }
    // The live place of the button's top start corner: the DraggableSample's offsetPosition, here on both axes.
    val offsetPosition = remember { mutableStateOf(Offset.Zero) }
    var lifted by remember { mutableStateOf(false) }
    var gliding by remember { mutableStateOf<Job?>(null) }
    val size = with(density) { ComposeButtonSize.roundToPx() }.let { IntSize(it, it) }
    val margin = with(density) { ComposeButtonMargin.roundToPx() }
    val top = WindowInsets.statusBars.getTop(density)
    val bottom = WindowInsets.navigationBars.getBottom(density)
    // The positions the top start of the button may take: 16 dp from every edge, the bars apart.
    val movementBounds = IntRect(
        left = margin,
        top = top + margin,
        right = max(margin, container.width - margin - size.width),
        bottom = max(top + margin, container.height - bottom - margin - size.height)
    )
    val minPx = Offset(movementBounds.left.toFloat(), movementBounds.top.toFloat())
    val maxPx = Offset(movementBounds.right.toFloat(), movementBounds.bottom.toFloat())

    // At rest the place follows the saved fraction and the window; never while a finger or a glide holds it.
    LaunchedEffect(container, movementBounds, snapFraction, size, startFraction) {
        if (container == IntSize.Zero || lifted) return@LaunchedEffect
        val at = applySnapFraction(IntRect(IntOffset.Zero, size), movementBounds, snapFraction ?: startFraction)
        offsetPosition.value = Offset(at.left.toFloat(), at.top.toFloat())
    }

    fun held() = IntRect(IntOffset(offsetPosition.value.x.roundToInt(), offsetPosition.value.y.roundToInt()), size)

    // The glide and the lift read the theme's expressive spatial springs.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    // not ported: expressive (the theme chooses the scheme, this reads the one it holds)
    val motionScheme = MaterialTheme.motionScheme

    // Glides to the nearer side, then keeps the fraction once, on landing.
    fun land(to: IntRect) {
        lifted = true
        gliding?.cancel()
        gliding = scope.launch {
            Animatable(offsetPosition.value, Offset.VectorConverter).animateTo(
                Offset(to.left.toFloat(), to.top.toFloat()),
                motionScheme.defaultSpatialSpec()
            ) { offsetPosition.value = value }
            lifted = false
            haptics.tick()
            onSnapFraction(getSnapFraction(to, movementBounds))
        }
    }

    // The delegated state is read inside the layer's block below, so the lift redraws the layer and never recomposes.
    val lift by animateFloatAsState(if (lifted) 1.12f else 1f, motionScheme.fastSpatialSpec(), label = "lift")
    Box(Modifier.fillMaxSize().onSizeChanged { container = it }) {
        if (container != IntSize.Zero) {
            Box(
                Modifier
                    .offset { IntOffset(offsetPosition.value.x.roundToInt(), offsetPosition.value.y.roundToInt()) }
                    .draggable2D(
                        state = rememberDraggable2DState { delta ->
                            if (!lifted) {
                                gliding?.cancel()
                                lifted = true
                                haptics.firm()
                            }
                            val across = if (direction == LayoutDirection.Rtl) -delta.x else delta.x
                            val newValue = offsetPosition.value + Offset(across, delta.y)
                            offsetPosition.value = Offset(newValue.x.coerceIn(minPx.x, maxPx.x), newValue.y.coerceIn(minPx.y, maxPx.y))
                        },
                        onDragStopped = { land(snapRectToClosestEdge(held(), movementBounds, STASH_TYPE_NONE)) }
                    )
                    // Lifted: a little larger; its shadow stays the pane's own Material elevation.
                    .graphicsLayer {
                        scaleX = lift
                        scaleY = lift
                    }
            ) {
                // TalkBack's move, on the button's own node: clickable merges its own descendants, so an action on a
                // parent would be a second stop with no name.
                val move = CustomAccessibilityAction(moveLabel) {
                    val now = held()
                    val other = if (now.left <= (movementBounds.left + movementBounds.right) / 2) STASH_TYPE_RIGHT else STASH_TYPE_LEFT
                    land(snapRectToClosestEdge(now, movementBounds, other))
                    true
                }
                // SMS's pane in the place of FloatingAction: a FAB's resting elevation (FabPrimaryContainerTokens'
                // ContainerElevation, Level3), the glass inside the circle only, so the shadow is not clipped.
                val look = LocalGlass.current
                val backdrop = LocalGlassBackdrop.current
                val base = Modifier.size(ComposeButtonSize)
                Box(
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                    modifier = when {
                        look != null && backdrop != null -> base.glassFloating(backdrop, CircleShape, look, tint = look.accentTint, lens = 1.4f, shadowElevation = ElevationTokens.Level3)
                        else -> base.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    }
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            haptics.firm()
                            onClick()
                        }
                        .semantics {
                            contentDescription = label
                            customActions = listOf(move)
                        }
                ) {
                    // The icon a sign on the accent wash: by its ratio against that wash over the ground, as FloatingPane
                    // reads its words on the same wash (requests.md point 59). Opaque, primaryContainer keeps its own.
                    val scheme = MaterialTheme.colorScheme
                    val tint = when {
                        look == null || backdrop == null -> scheme.onPrimaryContainer
                        look.dark -> readableOver(washedGround(look.ground, look.accentTint), scheme.onSurface, scheme.onPrimaryContainer, SIGN_CONTRAST)
                        else -> readableOver(washedGround(look.ground, look.accentTint), scheme.onPrimaryContainer, scheme.onSurface, SIGN_CONTRAST)
                    }
                    Icon(icon, contentDescription = null, tint = tint)
                }
            }
        }
    }
}

// The button's diameter, SMS's own (larger than the kit's TopActionSize), and MovableAction's gap to every edge.
internal val ComposeButtonSize = 64.dp
internal val ComposeButtonMargin = 16.dp

// The scale of the square composeX and composeY are read through (see Main).
private const val PlaceUnits = 10_000

private const val STASH_TYPE_NONE = 0
private const val STASH_TYPE_LEFT = 1
private const val STASH_TYPE_RIGHT = 2

// Bottom end: the end edge, at its lowest (a fraction of 2 on the clockwise ring below).
private const val BOTTOM_RIGHT = 2f
// Bottom start: the same ring, one edge on (the start edge, at its lowest).
private const val BOTTOM_LEFT = 3f

/**
 * Snaps the stackBounds to the closest side of the movementBounds and returns the new bounds (boundsOut). Only
 * the left and right sides are kept: the top and bottom edges of the original are left out, the height stays.
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/MovableAction.kt#snapRectToClosestEdge
 */
internal fun snapRectToClosestEdge(stackBounds: IntRect, movementBounds: IntRect, stashType: Int): IntRect {
    var leftEdge = stackBounds.left
    if (stashType == STASH_TYPE_LEFT) {
        leftEdge = movementBounds.left
    } else if (stashType == STASH_TYPE_RIGHT) {
        leftEdge = movementBounds.right
    }
    val boundedTop = max(movementBounds.top, min(movementBounds.bottom, stackBounds.top))
    val boundsOut: IntRect

    // Otherwise, just find the closest side
    val fromLeft = abs(leftEdge - movementBounds.left)
    val fromRight = abs(movementBounds.right - leftEdge)
    val shortest = min(fromLeft, fromRight)
    boundsOut = if (shortest == fromLeft) {
        IntRect(IntOffset(movementBounds.left, boundedTop), stackBounds.size)
    } else {
        IntRect(IntOffset(movementBounds.right, boundedTop), stackBounds.size)
    }
    return boundsOut
}

/**
 * Returns a fraction that describes where along the movementBounds the stackBounds are, clockwise from the
 * top left: 0 to 1 the top side, 1 to 2 the right side, 2 to 3 the bottom, 3 to 4 the left side.
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/MovableAction.kt#getSnapFraction
 */
internal fun getSnapFraction(stackBounds: IntRect, movementBounds: IntRect, stashType: Int = STASH_TYPE_NONE): Float {
    val tmpBounds = snapRectToClosestEdge(stackBounds, movementBounds, stashType)
    val widthFraction = (tmpBounds.left - movementBounds.left).toFloat() / movementBounds.width
    val heightFraction = (tmpBounds.top - movementBounds.top).toFloat() / movementBounds.height
    return if (tmpBounds.top == movementBounds.top) {
        widthFraction
    } else if (tmpBounds.left == movementBounds.right) {
        1f + heightFraction
    } else if (tmpBounds.top == movementBounds.bottom) {
        2f + (1f - widthFraction)
    } else {
        3f + (1f - heightFraction)
    }
}

/**
 * Moves the stackBounds along the movementBounds to the given snap fraction (see [getSnapFraction]).
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/MovableAction.kt#applySnapFraction
 */
internal fun applySnapFraction(stackBounds: IntRect, movementBounds: IntRect, snapFraction: Float): IntRect {
    var fraction = snapFraction
    val at = if (fraction < 1f) {
        IntOffset(movementBounds.left + (fraction * movementBounds.width).toInt(), movementBounds.top)
    } else if (fraction < 2f) {
        fraction -= 1f
        IntOffset(movementBounds.right, movementBounds.top + (fraction * movementBounds.height).toInt())
    } else if (fraction < 3f) {
        fraction -= 2f
        IntOffset(movementBounds.left + ((1f - fraction) * movementBounds.width).toInt(), movementBounds.bottom)
    } else {
        fraction -= 3f
        IntOffset(movementBounds.left, movementBounds.top + ((1f - fraction) * movementBounds.height).toInt())
    }
    return IntRect(at, stackBounds.size)
}
