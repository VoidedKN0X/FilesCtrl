package com.vknxworks.filesctrl.ui.components
import android.view.WindowManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.onFocusedBoundsChanged
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.view.WindowCompat
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalContentColor
import com.vknxworks.filesctrl.ui.theme.LocalCtrlColors
import com.vknxworks.filesctrl.ui.theme.islandToggle
import com.vknxworks.filesctrl.ui.theme.islandTrack
import com.vknxworks.filesctrl.ui.theme.islandBar
import com.vknxworks.filesctrl.ui.theme.islandInset
import com.vknxworks.filesctrl.ui.theme.glass

import androidx.compose.ui.draw.shadow
import com.vknxworks.filesctrl.ui.theme.PulseColors
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBoxScope
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.ui.unit.DpOffset
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.vknxworks.filesctrl.ui.pressScale
import com.vknxworks.filesctrl.ui.theme.CtrlColors
import com.vknxworks.filesctrl.ui.theme.CtrlFonts
import com.vknxworks.filesctrl.ui.theme.CtrlShapes
import com.vknxworks.filesctrl.ui.theme.CtrlType

// The "Ctrl / Signal" building blocks shared by every screen: top bars, cards, rows, switches, buttons,
// fields, dialogs and the floating bottom bar.

/** "FILES/CTRL" with the slash in the accent. */
@Composable
fun CtrlWordmark(name: String, modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(name.lowercase().replaceFirstChar { it.uppercase() } + "Ctrl", modifier = modifier, style = androidx.compose.material3.MaterialTheme.typography.titleSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** How many lines a name or detail in a list may take: two more with large text, where each line holds only a few words. */
@Composable
internal fun textLines(normal: Int): Int = if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) normal + 2 else normal

/** Mono, upper case section label ("PRIVACY", "NETWORK"). */
@Composable
fun CtrlSectionLabel(text: String, modifier: Modifier = Modifier, color: Color = CtrlColors.Muted, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = CtrlType.Label, color = color, maxLines = textLines(1), overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** 44dp rounded-square button with a 1dp border: back, close and other bar buttons. */
@Composable
fun CtrlSquareButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(44.dp)
            .pressScale(src, 0.92f)
            .clip(CtrlShapes.Control)
            .background(CtrlColors.Surface)
            .border(1.dp, CtrlColors.ControlBorder, CtrlShapes.Control)
            .clickable(src, indication = androidx.compose.material3.ripple(), enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, Modifier.size(20.dp), tint = if (enabled) CtrlColors.Text else CtrlColors.Inactive)
    }
}

/** A plain 44dp icon button for top bar actions. */
@Composable
fun CtrlIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = CtrlColors.Text,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(44.dp),
        colors = IconButtonDefaults.iconButtonColors(contentColor = tint, disabledContentColor = CtrlColors.Inactive),
    ) { Icon(icon, contentDescription, Modifier.size(22.dp)) }
}

/**
 * The 44dp profile button at the top right: surface fill, 1dp border, and a small accent square when
 * connected. [content] is the picture or initials.
 */
@Composable
fun CtrlAvatarButton(
    onClick: () -> Unit,
    contentDescription: String?,
    connected: Boolean = false,
    content: @Composable () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    Box(Modifier.size(44.dp).pressScale(src, 0.92f)) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CtrlShapes.Control)
                .background(CtrlColors.Surface)
                .border(1.dp, CtrlColors.ControlBorder, CtrlShapes.Control)
                .clickable(src, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick)
                .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
            contentAlignment = Alignment.Center,
        ) { content() }
        if (connected) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(3.dp, 3.dp)
                    .size(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(CtrlColors.Background)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(CtrlColors.Accent),
            )
        }
    }
}

/**
 * Main screen top bar: wordmark on the left, [actions] and the profile button on the right. No colour fill.
 * [statusBarPadding]: false when the screen already sits below the status bar.
 */
@Composable
fun CtrlTopBar(
    name: String,
    modifier: Modifier = Modifier,
    statusBarPadding: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    profile: (@Composable () -> Unit)? = null,
    showWordmark: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (statusBarPadding) Modifier.statusBarsPadding() else Modifier)
            .padding(start = 20.dp, end = 16.dp, top = 12.dp)
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showWordmark) CtrlWordmark(name)
        Spacer(Modifier.weight(1f))
        actions()
        if (profile != null) {
            Spacer(Modifier.width(6.dp))
            profile()
        }
    }
}

/** Sub screen top bar: a 44dp square back button, the title in the system font, and [actions]. */
@Composable
fun CtrlBackBar(
    title: String,
    onBack: () -> Unit,
    backDescription: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backIcon: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CtrlSquareButton(backIcon, backDescription, onBack)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = CtrlType.Title.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).sp),
                color = CtrlColors.Text,
                maxLines = textLines(1),
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = CtrlType.Meta, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

/** Secondary card: surface fill, 1dp border, 22dp corners. */
@Composable
fun CtrlCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    borderColor: Color = CtrlColors.CardBorder,
    contentPadding: PaddingValues = PaddingValues(vertical = 16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .glass()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding).islandInset(contentPadding),
        content = content,
    )
}

/** The one most important thing on a main screen: accent fill, dark content, mono label row, big number. */
@Composable
fun CtrlHeroCard(
    label: String,
    modifier: Modifier = Modifier,
    trailingLabel: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(src, 0.98f)
            .then(if (onClick != null) Modifier.clickable(src, indication = androidx.compose.material3.ripple(color = CtrlColors.Text), onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = CtrlType.LabelStrong, color = CtrlColors.Text, maxLines = textLines(1), overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (trailingLabel != null) Text(trailingLabel, style = CtrlType.LabelStrong.copy(letterSpacing = 0.sp), color = CtrlColors.Text, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 12.dp))
        }
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides CtrlColors.Text) {
            content()
        }
    }
}

/** 8dp status square with 2dp corners. */
@Composable
fun CtrlDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CtrlShapes.Dot).background(color))
}

/** Mono status text with its dot: accent while active, grey otherwise. */
@Composable
fun CtrlStatus(text: String, active: Boolean, modifier: Modifier = Modifier) {
    val color = if (active) CtrlColors.AccentText else CtrlColors.Inactive
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = CtrlType.Label.copy(letterSpacing = 0.1.em), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        CtrlDot(color)
    }
}

/** Mono protocol or ID chip with a thin border ("NFS", "SMB"). */
@Composable
fun CtrlChip(text: String, modifier: Modifier = Modifier, filled: Boolean = false) {
    Box(
        modifier
            .heightIn(min = 28.dp)
            .widthIn(min = 44.dp)
            .clip(RoundedCornerShape(percent = 50))
            .then(
                if (filled) Modifier.background(PulseColors.Strong)
                else Modifier.border(1.dp, CtrlColors.PinEmpty, RoundedCornerShape(percent = 50))
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(fontFamily = CtrlFonts.Mono, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
            color = if (filled) PulseColors.OnStrong else CtrlColors.Text,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 6dp progress bar with 3dp corners. */
@Composable
fun CtrlProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = CtrlColors.Text,
    trackColor: Color = CtrlColors.ProgressTrack,
) {
    val f = fraction.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(percent = 50)).background(trackColor)) {
        Box(Modifier.fillMaxWidth(f).height(6.dp).background(color))
    }
}

/** Rounded-rect switch, 52x32dp: accent track and dark knob when on, grey when off. */
@Composable
fun CtrlSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val track by animateColorAsState(if (checked) CtrlColors.Accent else CtrlColors.SwitchTrackOff, label = "track")
    val knob by animateColorAsState(if (checked) Color.White else CtrlColors.SwitchKnobOff, label = "knob")
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium), label = "knobX")
    Box(
        modifier
            .size(width = 52.dp, height = 32.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(percent = 50))
            .islandTrack(checked, track)
            .then(
                if (onCheckedChange != null) Modifier.toggleable(
                    value = checked, enabled = enabled, role = Role.Switch, onValueChange = islandToggle(onCheckedChange),
                ) else Modifier
            )
            .padding(4.dp),
    ) {
        Box(Modifier.offset(x = x).size(24.dp).clip(RoundedCornerShape(percent = 50)).background(knob))
    }
}

/** Main call to action: accent fill, dark text. */
@Composable
fun CtrlButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = height),
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.buttonColors(
            containerColor = PulseColors.Strong,
            contentColor = PulseColors.OnStrong,
            disabledContainerColor = CtrlColors.Raised,
            disabledContentColor = CtrlColors.Inactive,
        ),
        content = content,
    )
}

/** Secondary button: surface fill with a 1dp border. */
@Composable
fun CtrlSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = height),
        shape = CtrlShapes.Button,
        border = BorderStroke(1.dp, CtrlColors.ControlBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CtrlColors.Surface,
            contentColor = CtrlColors.Text,
            disabledContainerColor = CtrlColors.Surface,
            disabledContentColor = CtrlColors.Inactive,
        ),
        content = content,
    )
}

@Composable
fun ctrlFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = CtrlColors.Surface,
    unfocusedContainerColor = CtrlColors.Surface,
    disabledContainerColor = CtrlColors.Surface,
    errorContainerColor = CtrlColors.Surface,
    focusedBorderColor = CtrlColors.AccentText,
    unfocusedBorderColor = CtrlColors.ControlBorder,
    disabledBorderColor = CtrlColors.CardBorder,
    cursorColor = CtrlColors.AccentText,
    focusedLabelColor = CtrlColors.AccentText,
    unfocusedLabelColor = CtrlColors.Muted,
    focusedTextColor = CtrlColors.Text,
    unfocusedTextColor = CtrlColors.Text,
    focusedPlaceholderColor = CtrlColors.Inactive,
    unfocusedPlaceholderColor = CtrlColors.Inactive,
    focusedTrailingIconColor = CtrlColors.Text,
    unfocusedTrailingIconColor = CtrlColors.Muted,
)

/** Text field: surface fill, 1dp border, 16dp corners, accent border and cursor when focused. */
@Composable
fun CtrlTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled,
        label = label, placeholder = placeholder, trailingIcon = trailingIcon, suffix = suffix,
        supportingText = supportingText, isError = isError, visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, singleLine = singleLine,
        shape = CtrlShapes.Field, colors = ctrlFieldColors(),
    )
}

@Composable
fun CtrlTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled,
        label = label, placeholder = placeholder, trailingIcon = trailingIcon, suffix = suffix,
        supportingText = supportingText, isError = isError, visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, singleLine = singleLine,
        shape = CtrlShapes.Field, colors = ctrlFieldColors(),
    )
}

/** Dialog: surface fill, 26dp corners, 1dp border. Same slots as Material's AlertDialog. */
@Composable
fun CtrlAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    // A destructive or secret dialog (delete, Forgot PIN?, passwords, trusting a server): other apps' floating
    // windows are hidden over it while it shows.
    sensitive: Boolean = false,
    // The app lock's own dialogs ("Forgot PIN?"): also hidden from apps that misuse accessibility.
    lockDialog: Boolean = false,
) {
    // In a low window (a phone on its side) or with large text, title and text scroll together: the title alone left no room for the text, or the text's end was out of reach.
    val low = text != null && with(LocalDensity.current) { fontScale >= 1.3f || LocalWindowInfo.current.containerSize.height.toDp() < 480.dp }
    // On its side with the keyboard open there is room for the field or for the buttons, not for both: the buttons then come after the field.
    var keysOpen by remember { mutableStateOf(false) }
    val tight = keysOpen && text != null && with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() < 480.dp }
    val buttons = @Composable {
        // Under each other when they don't fit beside each other. Material's own row lets a button of two lines touch the next.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
            dismissButton?.invoke()
            confirmButton()
        }
    }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            if (sensitive || lockDialog) com.vknxworks.filesctrl.ui.lock.SensitiveWindowEffect(sensitiveData = lockDialog)
            KeyboardRoom { keysOpen = it }
            if (!tight) buttons()
        },
        modifier = (if (low) modifier.padding(horizontal = 16.dp) else modifier).border(1.dp, CtrlColors.CardBorder, CtrlShapes.Dialog),
        // Wider on a low screen: more of the text is in sight, and a button's words stay together.
        properties = DialogProperties(usePlatformDefaultWidth = !low),
        icon = icon.takeUnless { low },
        title = title.takeUnless { low },
        text = text?.let { { AllScrolls(icon.takeIf { low }, title.takeIf { low }, it, scrolls = low, if (tight) buttons else null) } },
        shape = CtrlShapes.Dialog,
        containerColor = CtrlColors.Surface,
        iconContentColor = CtrlColors.AccentText,
        titleContentColor = CtrlColors.Text,
        textContentColor = CtrlColors.Muted,
        tonalElevation = 0.dp,
    )
}

/**
 * With the keyboard open, a question keeps to the room above it: Android only moved it up as far as the field, and the
 * buttons stayed behind the keyboard. Android works out the place of a small window again only when it's asked to.
 */
@Composable
private fun KeyboardRoom(onChange: (Boolean) -> Unit) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    @Suppress("DEPRECATION")
    SideEffect { window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
    DisposableEffect(window) {
        var open = false
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { v, insets ->
            val now = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (now != open) {
                open = now
                onChange(now)
                v.post { if (v.isAttachedToWindow) window.attributes = window.attributes }
            }
            ViewCompat.onApplyWindowInsets(v, insets)
        }
        onDispose { ViewCompat.setOnApplyWindowInsetsListener(window.decorView, null) }
    }
}

/** Icon, title, text and, on its side with the keyboard open, the buttons in one scrolling part. The text keeps its place here in every case: moved elsewhere, its field would lose the focus. */
@Composable
private fun AllScrolls(icon: (@Composable () -> Unit)?, title: (@Composable () -> Unit)?, text: (@Composable () -> Unit)?, scrolls: Boolean, buttons: (@Composable () -> Unit)?) {
    val scroll = rememberScrollState()
    val tight = buttons != null
    val density = LocalDensity.current
    val view = LocalView.current
    val frame = remember { android.graphics.Rect() }
    var inside by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Where the field with the focus stands in the scrolling part, from its top.
    var field by remember { mutableStateOf<IntRange?>(null) }
    LaunchedEffect(tight, field, scroll.viewportSize) {
        val f = field ?: return@LaunchedEffect
        if (!tight) return@LaunchedEffect
        val margin = with(density) { 8.dp.roundToPx() }
        val room = scroll.viewportSize
        // Android moves the field itself as the keyboard comes up, not always far enough, and that ends a movement of this one:
        // it looks each time things have come to rest, until the field was in sight twice.
        var seen = 0
        while (seen < 2) {
            delay(120)
            snapshotFlow { scroll.isScrollInProgress }.first { !it }
            val top = f.first - margin
            val end = f.last + margin
            val to = when {
                end - top > room -> scroll.value.coerceIn(top, end - room)
                top < scroll.value -> top
                end - room > scroll.value -> end - room
                else -> scroll.value
            }.coerceIn(0, scroll.maxValue)
            if (to == scroll.value) seen++ else {
                seen = 0
                try { scroll.animateScrollTo(to) } catch (e: CancellationException) { currentCoroutineContext().ensureActive() }
            }
        }
    }
    Column(
        // Android measures a small window twice, first as if there were no keyboard: then everything fits, and what was scrolled jumped back to the top.
        // So this never takes more than the part of the window above the keyboard leaves (24 dp above, and 24 dp each under the text and at the end).
        // Without buttons under the text, the 24 dp there are the field's.
        (if (tight) Modifier.layout { m, c ->
            val gap = 24.dp.roundToPx()
            view.getWindowVisibleDisplayFrame(frame)
            val most = minOf(c.maxHeight, frame.height() - 3 * gap).coerceAtLeast(gap)
            val p = m.measure(c.copy(minHeight = 0, maxHeight = most + gap))
            layout(p.width, minOf(p.height, most)) { p.place(0, 0) }
        } else Modifier)
            .onFocusedBoundsChanged { at ->
                val here = inside
                field = if (at == null || here == null || !at.isAttached || !here.isAttached) null else here.localPositionOf(at, Offset.Zero).y.toInt().let { it..(it + at.size.height) }
            }
            .then(if (scrolls) Modifier.verticalScroll(scroll) else Modifier)
            .onPlaced { inside = it },
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = if (icon != null) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        icon?.let { CompositionLocalProvider(LocalContentColor provides CtrlColors.AccentText, it) }
        title?.let { CompositionLocalProvider(LocalContentColor provides CtrlColors.Text) { ProvideTextStyle(MaterialTheme.typography.headlineSmall, it) } }
        // A part of the text that scrolls by itself needs a limit here. A list longer than this one scrolls by itself.
        Box(if (scrolls) Modifier.heightIn(max = 4000.dp) else Modifier) { text?.invoke() }
        buttons?.let { Box(Modifier.align(Alignment.End)) { it() } }
    }
}

/** A sheet is a window of its own, and Material sets the colour of its status bar letters only once: they follow a change between light and dark here. */
@Composable
fun SheetBars() {
    val view = LocalView.current
    val dark = LocalCtrlColors.current.isDark
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
}

/** Draws the list-row divider along the top of a row, inset by [inset] on both sides. */
@Composable
fun Modifier.topDivider(inset: Dp = 0.dp, color: Color = CtrlColors.Divider): Modifier = drawBehind {
    val i = inset.toPx()
    drawRect(color, topLeft = Offset(i, 0f), size = Size(size.width - 2 * i, 1.dp.toPx()))
}

data class CtrlTab(val index: Int, val icon: ImageVector, val label: String, val badge: Int = 0)

/**
 * Floating bottom bar: 64dp tall, 22dp corners, 20dp from the sides and 12dp above the navigation bar.
 * The selected tab is an accent block with its icon and label; the others are icons only.
 */
@Composable
fun CtrlBottomBar(
    tabs: List<CtrlTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // What is left for the selected tab's name: the bar's width less its padding, the other tabs and this tab's icon.
        val labelStyle = androidx.compose.ui.text.TextStyle(fontFamily = CtrlFonts.Grotesk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val labelRoom = constraints.maxWidth - with(androidx.compose.ui.platform.LocalDensity.current) { (12 + (tabs.size - 1) * 50 + 36 + 18 + 8).dp.roundToPx() }
        Row(
            Modifier
                // Pulse: a floating pill only as wide as its tabs, translucent, with a soft shadow.
                .shadow(24.dp, RoundedCornerShape(percent = 50), ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
                .height(60.dp)
                .clip(RoundedCornerShape(percent = 50))
                .islandBar()
                .selectableGroup()
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { t ->
                val isSel = t.index == selected
                val src = remember { MutableInteractionSource() }
                val bg by animateColorAsState(if (isSel) PulseColors.TabFill else Color.Transparent, label = "tabBg")
                val tint by animateColorAsState(if (isSel) PulseColors.TabInk else CtrlColors.Muted, label = "tabTint")
                // The selected tab's label gives way first (big fonts, display size, long translations): the other
                // tabs keep their 48 dp and are never squeezed out of the bar.
                // Measured each time, never remembered: a name that didn't fit once (while the bar was still settling) isn't lost.
                val labelFits = !isSel || measurer.measure(t.label, labelStyle, maxLines = 1, softWrap = false).size.width <= labelRoom
                Row(
                    (if (isSel) Modifier.weight(1f, fill = false) else Modifier)
                        .height(48.dp)
                        .then(if (isSel) Modifier else Modifier.width(48.dp))
                        .pressScale(src, 0.92f)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(bg)
                        .selectable(
                            selected = isSel,
                            interactionSource = src,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                if (!isSel) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(t.index)
                            },
                        )
                        .animateContentSize()
                        .padding(horizontal = if (isSel) 18.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    BadgedBox(badge = { if (t.badge > 0) Badge { Text(if (t.badge > 99) "99+" else "${t.badge}") } }) {
                        Icon(t.icon, if (isSel && labelFits) null else t.label, Modifier.size(if (isSel) 18.dp else 20.dp), tint = tint)
                    }
                    // The label only when it fits whole (a cut-off "Pl…" helps nobody); the icon keeps the name for TalkBack.
                    if (isSel && labelFits) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            t.label, fontFamily = CtrlFonts.Grotesk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tint, maxLines = 1,
                            softWrap = false, overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Popup menu in the Signal look: flat palette surface, 16dp corners, 1dp card border and no shadow or tonal tint
 * (Material's default shadow drew a grey box around the popup). Same parameters as Material's DropdownMenu.
 */
@Composable
fun CtrlDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        shape = CtrlShapes.Menu,
        containerColor = CtrlColors.Surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, CtrlColors.CardBorder),
        content = content,
    )
}

/** Menu item colours: palette text, muted icons, palette disabled colour. */
@Composable
fun ctrlMenuItemColors(destructive: Boolean = false): MenuItemColors = MenuDefaults.itemColors(
    textColor = if (destructive) CtrlColors.Error else CtrlColors.Text,
    leadingIconColor = if (destructive) CtrlColors.Error else CtrlColors.Muted,
    trailingIconColor = CtrlColors.Muted,
    disabledTextColor = CtrlColors.Inactive,
    disabledLeadingIconColor = CtrlColors.Inactive,
    disabledTrailingIconColor = CtrlColors.Inactive,
)

/** A menu row with the Signal item colours. Same parameters as Material's DropdownMenuItem. */
@Composable
fun CtrlDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    DropdownMenuItem(
        text = text,
        onClick = onClick,
        modifier = modifier,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        enabled = enabled,
        colors = ctrlMenuItemColors(destructive),
    )
}

/** The exposed (anchored) version of [CtrlDropdownMenu], for ExposedDropdownMenuBox. */
@Composable
fun ExposedDropdownMenuBoxScope.CtrlExposedDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExposedDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = CtrlShapes.Menu,
        containerColor = CtrlColors.Surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, CtrlColors.CardBorder),
        content = content,
    )
}

/** The keyboard is open on a phone on its side: there is room for a page's title or for the field under it, not for both. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun keyboardOnItsSide(): Boolean =
    WindowInsets.isImeVisible && with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() < 480.dp }

/**
 * The room above a panel. Without it, a panel pads its own top by how near it is to the edge, which changes its height,
 * which moves it again: one that is almost as tall as the screen never came to rest, and didn't react to taps any more.
 */
@Composable
fun panelTop(): Modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
