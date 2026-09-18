package org.lineageos.settings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun HyperGlassSearchBarTrigger(
    placeholder: String,
    collapseProgress: () -> Float,
    backdrop: HyperBackdropState?,
    redrawSignal: () -> Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HyperTheme.colors
    val density = LocalDensity.current
    val blurRadiusPx = with(density) { 8.dp.toPx() }
    val maxTranslateYPx = with(density) { 24.dp.toPx() }
    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var barHeightPx by remember { mutableFloatStateOf(0f) }
    var barCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val fallbackBg = if (colors.isDark) Color(0xCC242426) else Color(0xCCF5F5F7)
    val glassRenderEffect = remember(barWidthPx, barHeightPx, blurRadiusPx, colors.isDark) {
        if (backdrop != null && barWidthPx > 1f && barHeightPx > 1f) {
            createMiuixGlassRenderEffect(
                widthPx = barWidthPx,
                heightPx = barHeightPx,
                blurRadiusPx = blurRadiusPx,
                isDark = colors.isDark,
            )
        } else {
            null
        }
    }

    val glassBorder = if (colors.isDark) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f)),
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.08f)),
        )
    }

    val p = collapseProgress().coerceIn(0f, 1f)
    val barAlpha = (1f - p * 1.45f).coerceIn(0f, 1f)
    val barScale = 1f - p * 0.06f
    val translateY = -p * maxTranslateYPx

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer {
                alpha = barAlpha
                scaleX = barScale
                scaleY = barScale
                translationY = translateY
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .shadow(
                    elevation = if (colors.isDark) 16.dp else 10.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.20f),
                    spotColor = Color.Black.copy(alpha = 0.25f),
                )
                .clip(CircleShape)
                .then(
                    if (barAlpha > 0.2f) {
                        Modifier.clickable(onClick = onClick)
                    } else {
                        Modifier
                    },
                )
                .onGloballyPositioned { coords ->
                    barCoordinates = coords
                    barWidthPx = coords.size.width.toFloat()
                    barHeightPx = coords.size.height.toFloat()
                },
        ) {
            if (backdrop != null && glassRenderEffect != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            renderEffect = glassRenderEffect
                            clip = true
                            shape = CircleShape
                        }
                        .drawBehind {
                            @Suppress("UNUSED_VARIABLE")
                            val trigger = redrawSignal()
                            val srcCoords = backdrop.coordinates
                            val dstCoords = barCoordinates
                            if (srcCoords != null && dstCoords != null &&
                                srcCoords.isAttached && dstCoords.isAttached
                            ) {
                                val offset = dstCoords.positionInWindow() - srcCoords.positionInWindow()
                                withTransform({
                                    translate(left = -offset.x, top = -offset.y)
                                }) {
                                    drawLayer(backdrop.graphicsLayer)
                                }
                            } else {
                                drawRect(fallbackBg)
                            }
                        },
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(fallbackBg),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .border(width = 0.85.dp, brush = glassBorder, shape = CircleShape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HyperSearchIcon(color = colors.onSurfaceSummary)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = placeholder,
                    style = HyperTheme.typography.body,
                    color = colors.onSurfaceSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun HyperSearchOverlay(
    visible: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    cancelText: String,
    emptyText: String,
    onDismiss: () -> Unit,
    resultsContent: @Composable () -> Unit,
    hasResults: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = HyperTheme.colors
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = visible) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
        modifier = modifier,
    ) {
        LaunchedEffect(visible) {
            if (visible) {
                try {
                    focusRequester.requestFocus()
                } catch (_: Exception) {
                }
            } else {
                focusManager.clearFocus()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {},
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 45.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HyperSearchIcon(
                            color = colors.onSurfaceSummary,
                            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = HyperTheme.typography.body,
                                    color = colors.onSurfaceSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                textStyle = HyperTheme.typography.body.copy(color = colors.onSurface),
                                cursorBrush = SolidColor(colors.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { focusManager.clearFocus() },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                            )
                        }
                        AnimatedVisibility(
                            visible = query.isNotEmpty(),
                            enter = fadeIn() + scaleIn(),
                            exit = fadeOut() + scaleOut(),
                        ) {
                            Box(modifier = Modifier.padding(end = 6.dp)) {
                                HyperSearchClearButton(onClick = { onQueryChange("") })
                            }
                        }
                    }

                    Text(
                        text = cancelText,
                        style = HyperTheme.typography.body,
                        color = colors.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .clickable(onClick = onDismiss),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    if (query.isBlank() || hasResults) {
                        resultsContent()
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = emptyText,
                                style = HyperTheme.typography.itemSummary,
                                color = colors.onSurfaceSummary,
                            )
                        }
                    }
                }
            }
        }
    }
}
