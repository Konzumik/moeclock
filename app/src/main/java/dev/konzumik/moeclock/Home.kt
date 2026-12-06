package dev.konzumik.moeclock

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.content.ComponentName
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REPO = "https://github.com/Konzumik/moeclock"
private const val MOE_COUNTER = "https://github.com/journey-ad/Moe-Counter"

private enum class Slot { MAIN, ALT }
private enum class Fetch { LOADING, READY, FAILED }

/** Downloads of the theme picker, a few at a time. */
private val downloads = Dispatchers.IO.limitedParallelism(4)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Home() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var settings by remember { mutableStateOf(Settings.load(context)) }
    var placed by remember { mutableIntStateOf(0) }
    // the widget may have switched slots while the app was in the background
    LifecycleResumeEffect(Unit) {
        settings = Settings.load(context)
        placed = MoeWidget.ids(context).size
        onPauseOrDispose { }
    }

    fun update(new: Settings, picker: Boolean = false) {
        settings = new
        new.save(context)
        scope.launch(Dispatchers.Default) {
            MoeWidget.refreshAll(context)
            if (picker) MoeWidget.updatePickerPreview(context)
        }
    }

    // both slots are downloaded up front, so the widget's tap never waits for the network
    var attempt by remember { mutableIntStateOf(0) }
    val fetch by produceState(Fetch.LOADING, settings.main, settings.alt, attempt) {
        val names = listOf(settings.main, settings.alt).distinct()
        if (names.all { Themes.isReady(context, it) }) {
            value = Fetch.READY
            return@produceState
        }
        value = Fetch.LOADING
        val ok = withContext(Dispatchers.IO) { names.map { Themes.download(context, it) }.all { it } }
        value = if (ok) Fetch.READY else Fetch.FAILED
        if (ok) withContext(Dispatchers.Default) {
            MoeWidget.refreshAll(context)
            MoeWidget.updatePickerPreview(context)
        }
    }

    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Themes.prune(context) } }

    var picking by remember { mutableStateOf<Slot?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                subtitle = { Text(stringResource(R.string.subtitle)) },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Hero(settings, fetch, onTap = { update(settings.copy(useAlt = !settings.useAlt)) }, onRetry = { attempt++ })

            SectionTitle(R.string.section_digits)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SlotCard(
                    stringResource(R.string.slot_main), settings.main, active = !settings.useAlt, fetch,
                    Modifier.weight(1f),
                ) { picking = Slot.MAIN }
                SlotCard(
                    stringResource(R.string.slot_alt), settings.alt, active = settings.useAlt, fetch,
                    Modifier.weight(1f),
                ) { picking = Slot.ALT }
            }

            SectionTitle(R.string.section_widget)
            WidgetCard(settings, placed, ::update)

            SectionTitle(R.string.section_lockscreen)
            // the Magisk module is for Evolution X, Android 12+; older phones get the widget only
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LockscreenCard(settings, snackbar, ::update)
            else LockscreenUnsupported()

            SectionTitle(R.string.section_about)
            AboutCard()
        }
    }

    picking?.let { slot ->
        ThemePicker(
            title = stringResource(if (slot == Slot.MAIN) R.string.picker_title_main else R.string.picker_title_alt),
            selected = if (slot == Slot.MAIN) settings.main else settings.alt,
            onPick = { name ->
                update(
                    if (slot == Slot.MAIN) settings.copy(main = name) else settings.copy(alt = name),
                    picker = slot == Slot.MAIN,
                )
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun SectionTitle(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
    )
}

/** The current time, big, in the active theme. Tapping it switches slots, like the widget. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero(settings: Settings, fetch: Fetch, onTap: () -> Unit, onRetry: () -> Unit) {
    val context = LocalContext.current
    val time = rememberTime()
    val date = rememberDate(time)
    val theme by produceState<Digits.Theme?>(null, settings.active, fetch) {
        value = withContext(Dispatchers.Default) { Digits.load(context, settings.active) }
    }
    val spin by rememberInfiniteTransition(label = "spin").animateFloat(
        0f, 360f, infiniteRepeatable(tween(90_000, easing = LinearEasing)), label = "spin",
    )
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onTap,
        enabled = fetch == Fetch.READY,
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().height(280.dp),
    ) {
        Box {
            Box(
                Modifier
                    .size(300.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 110.dp, y = (-70).dp)
                    .graphicsLayer { rotationZ = spin }
                    .clip(MaterialShapes.Cookie12Sided.toShape())
                    .background(colors.primary.copy(alpha = 0.10f)),
            )
            Box(
                Modifier
                    .size(120.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-36).dp, y = 40.dp)
                    .graphicsLayer { rotationZ = -spin * 2 }
                    .clip(MaterialShapes.Flower.toShape())
                    .background(colors.tertiary.copy(alpha = 0.14f)),
            )
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                Text(date, style = MaterialTheme.typography.titleLarge)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        theme != null -> AnimatedContent(
                            theme!!,
                            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut() },
                            label = "theme",
                        ) { t -> Clock(t, time, Modifier.fillMaxWidth().padding(vertical = 8.dp), limit = 170.dp) }
                        fetch == Fetch.FAILED -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                stringResource(R.string.download_failed),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                                // some ROMs (LineageOS and its forks) can deny network access per app
                                FilledTonalButton(onClick = {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                            .setData(Uri.fromParts("package", context.packageName, null)),
                                    )
                                }) { Text(stringResource(R.string.app_settings)) }
                            }
                        }
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LoadingIndicator(Modifier.size(64.dp))
                            Text(stringResource(R.string.downloading), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary) {
                        Text(
                            settings.active,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Icon(painterResource(R.drawable.ic_touch_app), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.hero_tap_hint),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SlotCard(label: String, name: String, active: Boolean, fetch: Fetch, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val theme by produceState<Digits.Theme?>(null, name, fetch) {
        value = withContext(Dispatchers.Default) { Digits.load(context, name, animate = false) }
    }
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (active) colors.secondaryContainer else colors.surfaceContainerHigh,
            contentColor = if (active) colors.onSecondaryContainer else colors.onSurface,
        ),
        border = if (active) BorderStroke(2.dp, colors.secondary) else null,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                if (active) Icon(painterResource(R.drawable.ic_check), stringResource(R.string.slot_showing), Modifier.size(18.dp))
            }
            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                theme?.let { Clock(it, "12", Modifier.fillMaxSize(), limit = 64.dp, animate = false) }
                    ?: LoadingIndicator(Modifier.size(40.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (Themes.isAdult(name)) {
                    Spacer(Modifier.width(6.dp))
                    AdultBadge()
                }
            }
            Text(stringResource(R.string.change), style = MaterialTheme.typography.labelMedium, color = colors.primary)
        }
    }
}

@Composable
private fun AdultBadge() {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
        Text(
            stringResource(R.string.adult_badge),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

/** M3 Expressive connected button group with one choice. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> Choice(options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, (value, label) ->
            ToggleButton(
                checked = value == selected,
                onCheckedChange = { onSelect(value) },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun WidgetCard(settings: Settings, placed: Int, update: (Settings, Boolean) -> Unit) {
    val context = LocalContext.current
    SectionCard {
        Text(stringResource(R.string.tap_action), style = MaterialTheme.typography.titleSmall)
        Choice(
            listOf(
                TapAction.SWITCH to stringResource(R.string.tap_switch),
                TapAction.ALARMS to stringResource(R.string.tap_alarms),
                TapAction.NOTHING to stringResource(R.string.tap_nothing),
            ),
            settings.tap,
        ) { update(settings.copy(tap = it), false) }

        Text(stringResource(R.string.background), style = MaterialTheme.typography.titleSmall)
        Choice(
            listOf(
                WidgetBackground.NONE to stringResource(R.string.background_none),
                WidgetBackground.CARD to stringResource(R.string.background_card),
            ),
            settings.background,
        ) { update(settings.copy(background = it), true) }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.show_date), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(settings.showDate, onCheckedChange = { update(settings.copy(showDate = it), true) })
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_widgets), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                if (placed > 0) stringResource(R.string.widgets_placed, placed) else stringResource(R.string.widget_none_placed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        val manager = remember { AppWidgetManager.getInstance(context) }
        if (manager.isRequestPinAppWidgetSupported) {
            FilledTonalButton(
                onClick = { manager.requestPinAppWidget(ComponentName(context, MoeWidget::class.java), null, null) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(painterResource(R.drawable.ic_add_to_home_screen), null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.add_widget))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LockscreenCard(settings: Settings, snackbar: SnackbarHostState, update: (Settings, Boolean) -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val module = remember { Lockscreen.module(context) }
    SectionCard {
        if (module == null) {
            Row {
                Icon(painterResource(R.drawable.ic_lock), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.lockscreen_module_missing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { uri.openUri("$REPO#lock-screen-and-aod") }) {
                Text(stringResource(R.string.lockscreen_how))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Icon(painterResource(R.drawable.ic_open_in_new), null, Modifier.size(ButtonDefaults.IconSize))
            }
            return@SectionCard
        }
        var choice by remember { mutableStateOf(settings.lockscreen ?: LockscreenFont.MAIN) }
        var confirm by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        Choice(
            listOf(
                LockscreenFont.MAIN to module.first,
                LockscreenFont.ALT to module.second,
                LockscreenFont.OFF to stringResource(R.string.lockscreen_off),
            ),
            choice,
        ) { choice = it }
        Text(
            stringResource(R.string.lockscreen_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = { confirm = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            if (busy) LoadingIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
            else Text(stringResource(R.string.lockscreen_apply))
        }
        if (confirm) {
            val done = stringResource(R.string.lockscreen_done)
            val failed = stringResource(R.string.lockscreen_failed)
            AlertDialog(
                onDismissRequest = { confirm = false },
                icon = { Icon(painterResource(R.drawable.ic_lock), null) },
                title = { Text(stringResource(R.string.lockscreen_confirm_title)) },
                text = { Text(stringResource(R.string.lockscreen_confirm_text)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirm = false
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { runCatching { Lockscreen.apply(choice) } }
                            busy = false
                            result.onSuccess {
                                update(settings.copy(lockscreen = choice), false)
                                snackbar.showSnackbar(done)
                            }.onFailure { snackbar.showSnackbar(failed.format(it.message ?: it.javaClass.simpleName)) }
                        }
                    }) { Text(stringResource(R.string.restart)) }
                },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
}

@Composable
private fun LockscreenUnsupported() {
    SectionCard {
        Row {
            Icon(painterResource(R.drawable.ic_lock), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.lockscreen_unsupported),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AboutCard() {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }
    SectionCard {
        Row {
            Icon(painterResource(R.drawable.ic_info), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.about_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { uri.openUri(MOE_COUNTER) }) {
                Icon(painterResource(R.drawable.ic_palette), null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.about_moe_counter))
            }
            FilledTonalButton(onClick = { uri.openUri(REPO) }) {
                Icon(painterResource(R.drawable.ic_code), null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.about_source))
            }
        }
        Text(
            stringResource(R.string.version, version),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Every theme as a live tile; a tile downloads its theme the first time it scrolls into view. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePicker(title: String, selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(
                pluralStringResource(R.plurals.picker_hint, Themes.all.size, Themes.all.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(156.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(Themes.all, key = { it }) { name -> ThemeTile(name, name == selected) { onPick(name) } }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThemeTile(name: String, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    val theme by produceState<Result<Digits.Theme>?>(null, name, attempt) {
        value = null
        value = withContext(downloads) {
            if (Themes.download(context, name)) Digits.load(context, name, animate = false)?.let { Result.success(it) }
            else null
        } ?: Result.failure(Exception())
    }
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = { if (theme?.isSuccess == true) onClick() else if (theme?.isFailure == true) attempt++ },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
            contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        ),
        border = if (selected) BorderStroke(2.dp, colors.secondary) else null,
    ) {
        Box(Modifier.fillMaxWidth().height(84.dp).padding(10.dp), contentAlignment = Alignment.Center) {
            val t = theme
            when {
                t == null -> LoadingIndicator(Modifier.size(40.dp))
                t.isSuccess -> Clock(t.getOrThrow(), "1234", Modifier.fillMaxSize(), limit = 64.dp, animate = false)
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_refresh), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.picker_offline), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (Themes.isAdult(name)) {
                Spacer(Modifier.width(6.dp))
                AdultBadge()
            }
        }
    }
}
