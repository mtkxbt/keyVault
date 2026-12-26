package com.keyvault.app.ui.components

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.view.WindowCompat
import com.keyvault.app.crypto.DerivedWalletAddresses
import com.keyvault.app.crypto.VaultCrypto
import com.keyvault.app.ui.theme.JetBrainsMonoFontFamily
import com.keyvault.app.ui.theme.KeyVaultRadius
import com.keyvault.app.ui.theme.KeyVaultSpacing
import com.keyvault.app.ui.theme.LocalKeyVaultColors
import kotlinx.coroutines.delay

private val MotionEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = tween(durationMillis = 120, easing = MotionEasing),
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun VaultBrandLogo(
    fontSizeSp: Int = 19,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKeyVaultColors.current
    Text(
        text = "keyVault",
        color = colors.ink,
        fontSize = fontSizeSp.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (fontSizeSp * -0.02f).sp,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

@Composable
fun ThemeToggleIconButton(
    isDark: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKeyVaultColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(40.dp)
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onToggle,
            ),
    ) {
        Icon(
            imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
            contentDescription = if (isDark) "Switch to light mode" else "Switch to dark mode",
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun NumericPinField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showVisibilityToggle: Boolean = false,
    large: Boolean = false,
) {
    val colors = LocalKeyVaultColors.current
    var visible by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }

    val height = if (large) 48.dp else 44.dp
    val borderColor = if (focused) colors.focusRing else colors.borderHairline

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(KeyVaultRadius.InputShape)
            .background(colors.surface)
            .border(1.dp, borderColor, KeyVaultRadius.InputShape)
            .padding(start = 16.dp, end = if (showVisibilityToggle) 4.dp else 16.dp),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = colors.inkMuted.copy(alpha = 0.75f),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { next ->
                    onValueChange(VaultCrypto.sanitizeNumericPin(next))
                },
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    autoCorrectEnabled = false,
                ),
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                cursorBrush = SolidColor(colors.focusRing),
                textStyle = TextStyle(
                    color = colors.ink,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = if (large) 17.sp else 14.sp,
                    letterSpacing = if (large) 2.sp else 1.2.sp,
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }

        if (showVisibilityToggle) {
            val toggleInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .pressScale(toggleInteraction)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = toggleInteraction,
                        indication = null,
                        onClick = { visible = !visible },
                    ),
            ) {
                Icon(
                    imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (visible) "Hide PIN" else "Show PIN",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private class AnchoredPopupPositionProvider(
    private val alignment: Alignment.Horizontal,
    private val verticalGapPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = when (alignment) {
            Alignment.End -> anchorBounds.right - popupContentSize.width
            else -> anchorBounds.left
        }.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))

        val belowY = anchorBounds.bottom + verticalGapPx
        val aboveY = anchorBounds.top - popupContentSize.height - verticalGapPx
        val y = if (belowY + popupContentSize.height <= windowSize.height || aboveY < 0) {
            belowY
        } else {
            aboveY
        }.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))

        return IntOffset(x, y)
    }
}

@Composable
fun AnchoredPopover(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start,
    verticalGap: Dp = 6.dp,
    shadowElevation: Dp = 2.dp,
    content: @Composable () -> Unit,
) {
    if (!expanded) return
    val colors = LocalKeyVaultColors.current
    val density = LocalDensity.current
    val verticalGapPx = with(density) { verticalGap.roundToPx() }
    val positionProvider = remember(alignment, verticalGapPx) {
        AnchoredPopupPositionProvider(alignment, verticalGapPx)
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderHairline),
            shadowElevation = shadowElevation,
            modifier = modifier,
        ) {
            content()
        }
    }
}

data class SelectOption<T>(
    val value: T,
    val label: String,
)

val AUTO_LOCK_OPTIONS = listOf(
    SelectOption(1, "1 minute"),
    SelectOption(5, "5 minutes"),
    SelectOption(15, "15 minutes"),
)

val MAX_ATTEMPTS_OPTIONS = listOf(
    SelectOption(3, "3 tries"),
    SelectOption(5, "5 tries"),
    SelectOption(10, "10 tries"),
)

@Composable
fun <T> VaultSelectDropdown(
    selectedValue: T?,
    options: List<SelectOption<T>>,
    placeholder: String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    valuePrefix: String? = null,
) {
    val colors = LocalKeyVaultColors.current
    val density = LocalDensity.current
    var expanded by remember { mutableStateOf(false) }
    var triggerWidthPx by remember { mutableIntStateOf(0) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 150, easing = MotionEasing),
        label = "selectChevronRotation",
    )
    val selectedLabel = options.firstOrNull { it.value == selectedValue }?.label
    val displayText = when {
        selectedLabel == null -> placeholder
        valuePrefix != null -> "$valuePrefix: $selectedLabel"
        else -> selectedLabel
    }
    val triggerWidth = with(density) { triggerWidthPx.toDp() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                triggerWidthPx = coordinates.size.width
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(KeyVaultRadius.InputShape)
                .background(colors.surface)
                .border(
                    width = 1.dp,
                    color = if (expanded) colors.focusRing else colors.borderHairline,
                    shape = KeyVaultRadius.InputShape,
                )
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = displayText,
                color = if (selectedLabel != null) colors.ink else colors.inkMuted.copy(alpha = 0.75f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.inkMuted,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(chevronRotation),
            )
        }

        AnchoredPopover(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            alignment = Alignment.Start,
            verticalGap = 6.dp,
            shadowElevation = 2.dp,
            modifier = if (triggerWidthPx > 0) Modifier.width(triggerWidth) else Modifier,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 224.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(4.dp),
            ) {
                options.forEach { option ->
                    val isSelected = option.value == selectedValue
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) colors.accentSoft else Color.Transparent)
                            .clickable {
                                onSelect(option.value)
                                expanded = false
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = option.label,
                            color = if (isSelected) colors.accent else colors.ink,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorAlertBox(
    message: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKeyVaultColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(colors.dangerSoft)
            .padding(12.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = colors.danger,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = message,
            color = colors.danger,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 16.sp,
        )
    }
}

@Composable
fun PrimaryPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isBusy: Boolean = false,
    height: Dp = 44.dp,
    fontSize: TextUnit = 14.sp,
) {
    val colors = LocalKeyVaultColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled && !isBusy,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.onAccent,
            disabledContainerColor = colors.accent.copy(alpha = 0.5f),
            disabledContentColor = colors.onAccent.copy(alpha = 0.8f),
        ),
        border = if (colors.accentBorder != Color.Transparent) {
            BorderStroke(1.dp, colors.accentBorder)
        } else {
            null
        },
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier
            .height(height)
            .pressScale(interactionSource),
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                color = colors.onAccent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Text(
                text = label,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun SecondaryPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 44.dp,
    fontSize: TextUnit = 14.sp,
) {
    val colors = LocalKeyVaultColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.surface,
            contentColor = colors.inkSecondary,
            disabledContainerColor = colors.surface.copy(alpha = 0.6f),
            disabledContentColor = colors.inkMuted,
        ),
        border = BorderStroke(1.dp, colors.borderHairline),
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = modifier
            .height(height)
            .pressScale(interactionSource),
    ) {
        Text(
            text = label,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun AnimatedModalDialog(
    onDismissRequest: () -> Unit,
    maxWidth: Dp = 672.dp,
    scrollable: Boolean = true,
    useDialogWindow: Boolean = true,
    content: @Composable () -> Unit,
) {
    val visibleState = remember {
        MutableTransitionState(false).apply { targetState = true }
    }
    val easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val slideOffsetPx = with(LocalDensity.current) { 10.dp.roundToPx() }
    val dialogMaxWidth = maxWidth

    if (!useDialogWindow) {
        BackHandler(onBack = onDismissRequest)
        AnimatedModalContent(
            visibleState = visibleState,
            maxWidth = dialogMaxWidth,
            scrollable = scrollable,
            easing = easing,
            slideOffsetPx = slideOffsetPx,
            onDismissRequest = onDismissRequest,
            content = content,
        )
        return
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { window ->
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setDimAmount(0f)
                window.setFlags(
                    WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE,
                )
                @Suppress("DEPRECATION")
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val attrs = window.attributes
                    attrs.layoutInDisplayCutoutMode =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                    window.attributes = attrs
                }
            }
        }

        AnimatedModalContent(
            visibleState = visibleState,
            maxWidth = dialogMaxWidth,
            scrollable = scrollable,
            easing = easing,
            slideOffsetPx = slideOffsetPx,
            onDismissRequest = onDismissRequest,
            content = content,
        )
    }
}

@Composable
private fun AnimatedModalContent(
    visibleState: MutableTransitionState<Boolean>,
    maxWidth: Dp,
    scrollable: Boolean,
    easing: CubicBezierEasing,
    slideOffsetPx: Int,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    AnimatedVisibility(
        visibleState = visibleState,
        enter = fadeIn(tween(180, easing = easing)),
        exit = fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.backdrop)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                )
                .safeDrawingPadding(),
        ) {
            if (scrollable) {
                val scrollState = rememberScrollState()
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val viewportMinHeight = maxHeight
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .heightIn(min = viewportMinHeight)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismissRequest,
                            )
                            .padding(KeyVaultSpacing.stack),
                    ) {
                        AnimatedModalCard(
                            visibleState = visibleState,
                            maxWidth = maxWidth,
                            easing = easing,
                            slideOffsetPx = slideOffsetPx,
                            content = content,
                        )
                    }
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismissRequest,
                        )
                        .padding(KeyVaultSpacing.stack),
                ) {
                    AnimatedModalCard(
                        visibleState = visibleState,
                        maxWidth = maxWidth,
                        easing = easing,
                        slideOffsetPx = slideOffsetPx,
                        content = content,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedModalCard(
    visibleState: MutableTransitionState<Boolean>,
    maxWidth: Dp,
    easing: CubicBezierEasing,
    slideOffsetPx: Int,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visibleState = visibleState,
        enter = fadeIn(tween(220, easing = easing)) +
            scaleIn(initialScale = 0.975f, animationSpec = tween(220, easing = easing)) +
            slideInVertically(initialOffsetY = { slideOffsetPx }, animationSpec = tween(220, easing = easing)),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            content()
        }
    }
}

@Composable
fun KeyVaultConfirmDialog(
    open: Boolean,
    title: String,
    description: String,
    confirmLabel: String = "Delete",
    cancelLabel: String = "Cancel",
    isBusy: Boolean = false,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    if (!open) return
    val colors = LocalKeyVaultColors.current

    AnimatedModalDialog(
        onDismissRequest = { if (!isBusy) onCancel() },
        maxWidth = 384.dp,
        scrollable = false,
        useDialogWindow = false,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderHairline),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(KeyVaultSpacing.row),
                modifier = Modifier.padding(KeyVaultSpacing.card),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = title,
                        color = colors.ink,
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.37).sp,
                    )
                    Text(
                        text = description,
                        color = colors.inkMuted,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val confirmInteraction = remember { MutableInteractionSource() }
                    SecondaryPillButton(
                        label = cancelLabel,
                        onClick = onCancel,
                        enabled = !isBusy,
                        height = 40.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = onConfirm,
                        enabled = !isBusy,
                        interactionSource = confirmInteraction,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.dangerFill,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .pressScale(confirmInteraction),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Text(
                                text = confirmLabel,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WalletAddressesCard(
    addresses: DerivedWalletAddresses,
    masked: Boolean = false,
    onCopyAddress: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKeyVaultColors.current
    var copiedKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedKey) {
        if (copiedKey != null) {
            delay(2000)
            copiedKey = null
        }
    }

    val rows = listOf(
        Triple("eth", "EVM", addresses.ethAddress),
        Triple("btc", "Bitcoin", addresses.btcAddress),
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(KeyVaultSpacing.row),
        modifier = modifier.fillMaxWidth(),
    ) {
        rows.forEach { (key, network, address) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(KeyVaultRadius.md))
                    .background(colors.surfaceSubtle)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = if (masked) "••••••••••••••••••••••••••••••••••••••••" else address,
                    color = colors.ink,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f),
                )

                val copyInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .pressScale(copyInteraction)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            enabled = !masked,
                            interactionSource = copyInteraction,
                            indication = null,
                            onClick = {
                                if (!masked) {
                                    onCopyAddress(address)
                                    copiedKey = key
                                }
                            },
                        ),
                ) {
                    Icon(
                        imageVector = if (!masked && copiedKey == key) {
                            Icons.Outlined.Check
                        } else {
                            Icons.Outlined.ContentCopy
                        },
                        contentDescription = if (masked) {
                            "Reveal to copy $network address"
                        } else {
                            "Copy $network address"
                        },
                        tint = when {
                            masked -> colors.inkMuted.copy(alpha = 0.35f)
                            copiedKey == key -> colors.accent
                            else -> colors.inkMuted
                        },
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyVaultTooltip(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier) {
            content()
        }
        return
    }
    val colors = LocalKeyVaultColors.current
    val isDark = colors.canvas.luminance() < 0.5f
    val tooltipShape = RoundedCornerShape(8.dp)
    val tooltipState = rememberTooltipState()

    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(
            spacingBetweenTooltipAndAnchor = 8.dp,
        ),
        tooltip = {
            Surface(
                shape = tooltipShape,
                color = if (isDark) colors.surfaceSubtle else colors.ink,
                contentColor = if (isDark) colors.ink else Color.White,
                shadowElevation = if (isDark) 8.dp else 6.dp,
                border = if (isDark) BorderStroke(1.dp, colors.borderHairline) else null,
            ) {
                Text(
                    text = text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                    letterSpacing = (-0.07).sp,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        },
        state = tooltipState,
        modifier = modifier,
        content = content,
    )
}


