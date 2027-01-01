package com.mcloudmusic.app

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow as BackdropShadow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Fraction of an item's width the finger must travel sideways before releasing triggers delete. */
private const val SWIPE_DELETE_TRIGGER = 0.34f

/** Warm orange used for the translucent delete glass and irreversible-action accents. */
private val DeleteOrange = Color(0xFFF2A65A)

/** Visual treatments for the swipe-to-delete overlay, offered as a user-selectable style. */
internal enum class SwipeGlassStyle(
    val key: String,
    val label: String,
    val description: String,
) {
    /** Clear water lens: strong refraction, crisp rim highlight, no tint. */
    CLEAR("clear", "清水透镜", "折射最强，像一层会扭曲画面的清水"),
    /** Clear lens plus a moving liquid-light sheen across the surface. */
    SHIMMER("shimmer", "流光水波", "清水折射 + 流动的白色水光"),
    /** Soft frosted glass: strong blur, milky haze, calm low-contrast feel. */
    FROST("frost", "磨砂雾面", "强模糊、柔和低对比，不扭曲文字"),
    /** Compact water-drop lens that sits on the trailing edge instead of covering the whole row. */
    DROP("drop", "水滴聚焦", "只突出一个玻璃水滴，其余保持清晰"),
}

/** App-wide selected delete overlay, persisted through [SettingsStore.deleteGlassStyle]. */
internal var SwipeGlassStyleState by mutableStateOf(SwipeGlassStyle.DROP)

internal fun parseSwipeGlassStyle(key: String?): SwipeGlassStyle =
    SwipeGlassStyle.entries.firstOrNull { it.key == key?.trim()?.lowercase() }
        ?: SwipeGlassStyle.DROP

/** Debug-only override used to preview the delete-glass options. */
internal var SwipeGlassStyleOverride: SwipeGlassStyle? = null

private fun BackdropEffectScope.swipeLens(height: Dp, amount: Dp, dispersion: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        lens(height.toPx(), amount.toPx(), chromaticAberration = dispersion)
    }
}

/** Clear water: strong refraction with tiny chromatic dispersion and almost no fill. */
private fun Modifier.clearSwipeGlass(backdrop: Backdrop, shape: Shape): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(1f.dp.toPx())
        swipeLens(18.dp, 34.dp, dispersion = true)
    },
    highlight = { Highlight(width = 1f.dp, alpha = 0.92f) },
    shadow = {
        BackdropShadow(
            radius = 18.dp,
            offset = DpOffset(0.dp, 6.dp),
            color = Color.Black.copy(alpha = if (isLightTheme) 0.14f else 0.28f),
        )
    },
    onDrawSurface = {
        drawRect(if (isLightTheme) Color(0x24FFFFFF) else Color(0x12FFFFFF))
    },
)

/** Shimmering water: clear lens base with room for a moving light band on top. */
private fun Modifier.shimmerSwipeGlass(backdrop: Backdrop, shape: Shape): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(1.5f.dp.toPx())
        swipeLens(16.dp, 30.dp, dispersion = true)
    },
    highlight = { Highlight(width = 1f.dp, alpha = 0.95f) },
    shadow = {
        BackdropShadow(
            radius = 18.dp,
            offset = DpOffset(0.dp, 6.dp),
            color = Color.Black.copy(alpha = if (isLightTheme) 0.14f else 0.28f),
        )
    },
    onDrawSurface = {
        drawRect(if (isLightTheme) Color(0x1FFFFFFF) else Color(0x14E8F7FF))
    },
)

/** Frosted mist: heavy blur and a soft milky surface, without lens distortion. */
private fun Modifier.frostedSwipeGlass(backdrop: Backdrop, shape: Shape): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(14.dp.toPx())
    },
    highlight = { Highlight(width = 0.8f.dp, alpha = 0.55f) },
    shadow = {
        BackdropShadow(
            radius = 18.dp,
            offset = DpOffset(0.dp, 6.dp),
            color = Color.Black.copy(alpha = if (isLightTheme) 0.12f else 0.26f),
        )
    },
    onDrawSurface = {
        drawRect(if (isLightTheme) Color(0x80FFFFFF) else Color(0x4A1A1D24))
    },
)

/**
 * Swipe an item sideways (left or right) to lay a clear, refractive
 * liquid-glass delete sheet directly over it. This composable only owns the gesture; the sheet is
 * drawn by [SwipeDeleteOverlayHost] as a sibling above the list because the
 * backdrop source must not contain the glass that refracts it. Crossing
 * [SWIPE_DELETE_TRIGGER] and releasing calls [onTrigger]; releasing earlier
 * simply removes the sheet.
 */
@Composable
internal fun SwipeDeleteBox(
    state: SwipeDeleteState,
    onTrigger: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val owner = remember { Any() }
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var width by remember { mutableIntStateOf(0) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    DisposableEffect(owner) {
        onDispose { state.clearOverlay(owner) }
    }
    Box(
        modifier = modifier
            .onSizeChanged { width = it.width }
            .onGloballyPositioned { coordinates[0] = it }
            .pointerInput(width) {
                if (width <= 0) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragOffset = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragOffset = (dragOffset + dragAmount).coerceIn(-width.toFloat(), width.toFloat())
                        val progress = (abs(dragOffset) / width).coerceIn(0f, 1f)
                        val bounds = coordinates[0]?.takeIf { it.isAttached }?.boundsInRoot()
                        if (bounds != null && progress > 0f) {
                            state.showOverlay(owner, bounds, progress)
                        } else {
                            state.clearOverlay(owner)
                        }
                    },
                    onDragEnd = {
                        val crossed = width > 0 && abs(dragOffset) / width >= SWIPE_DELETE_TRIGGER
                        dragOffset = 0f
                        state.clearOverlay(owner)
                        if (crossed) onTrigger()
                    },
                    onDragCancel = {
                        dragOffset = 0f
                        state.clearOverlay(owner)
                    },
                )
            },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) { content() }
    }
}

/**
 * Confirmation dialog offered after the swipe gesture fires. There is one
 * deletion effect: remove the item from the list and permanently delete its
 * original file from Quark Drive. The extra confirmation prevents an
 * accidental swipe from irreversibly deleting cloud content.
 */
@Composable
internal fun DeleteConfirmDialog(
    title: String,
    deleting: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(onDismissRequest = { if (!deleting) onDismiss() }) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = InkSurface,
            border = BorderStroke(1.dp, Hairline),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(DeleteOrange.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = DeleteOrange,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    text = "删除「${title.take(36)}${if (title.length > 36) "…" else ""}」",
                    color = Warm,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "将同时从列表和夸克网盘中删除",
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Button(
                    onClick = onConfirm,
                    enabled = !deleting,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeleteOrange.copy(alpha = 0.18f),
                        contentColor = DeleteOrange,
                        disabledContainerColor = DeleteOrange.copy(alpha = 0.08f),
                        disabledContentColor = DeleteOrange.copy(alpha = 0.55f),
                    ),
                    border = BorderStroke(1.dp, DeleteOrange.copy(alpha = 0.55f)),
                ) {
                    if (deleting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = DeleteOrange,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("正在删除…", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("彻底删除", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(
                    text = "原文件会从夸克网盘永久删除，无法恢复。",
                    color = Muted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null && !deleting) {
                    Text(
                        text = "删除失败：$error",
                        color = DeleteOrange,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !deleting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("取消", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

internal data class DeleteTarget(val id: String, val title: String)

/** Per-screen state for the swipe gesture's confirmation dialog and cloud request. */
@Stable
internal class SwipeDeleteState {
    var target by mutableStateOf<DeleteTarget?>(null)
        private set
    var deleting by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var overlayOwner: Any? = null
    var overlayBounds by mutableStateOf(Rect.Zero)
        private set
    var overlayProgress by mutableFloatStateOf(0f)
        private set

    internal fun showOverlay(owner: Any, bounds: Rect, progress: Float) {
        if (progress <= 0f) {
            clearOverlay(owner)
            return
        }
        overlayOwner = owner
        overlayBounds = bounds
        overlayProgress = progress.coerceIn(0f, 1f)
    }

    internal fun clearOverlay(owner: Any) {
        if (overlayOwner !== owner) return
        overlayOwner = null
        overlayProgress = 0f
    }

    fun request(id: String, title: String) {
        if (deleting) return
        error = null
        target = DeleteTarget(id, title)
    }

    fun dismiss() {
        if (deleting) return
        target = null
        error = null
    }

    internal fun beginCloudDelete() {
        if (deleting) return
        deleting = true
        error = null
    }

    internal fun cloudDeleteSucceeded() {
        deleting = false
        target = null
        error = null
    }

    internal fun cloudDeleteFailed(message: String) {
        deleting = false
        error = message
    }
}

@Composable
internal fun rememberSwipeDeleteState(): SwipeDeleteState = remember { SwipeDeleteState() }

/**
 * Draws the selected liquid-glass delete overlay over the item currently being
 * swiped. Place this as a sibling above the list that owns the
 * `glassBackdropSource(backdrop)` layer so the backdrop never draws into itself.
 */
@Composable
internal fun SwipeDeleteOverlayHost(
    state: SwipeDeleteState,
    backdrop: Backdrop,
) {
    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val progress = state.overlayProgress
    val style = SwipeGlassStyleOverride ?: SwipeGlassStyleState
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { hostOrigin = it.positionInRoot() },
    ) {
        if (progress > 0.01f) {
            val bounds = state.overlayBounds
            if (bounds.width > 0f && bounds.height > 0f) {
                val shape = RoundedCornerShape(16.dp)
                val sheetAlpha = (progress * 2.4f).coerceIn(0f, 1f)
                val label = if (progress >= SWIPE_DELETE_TRIGGER) "松手删除" else "继续滑动"
                val widthDp = with(density) { bounds.width.toDp() }
                val position = Modifier
                    .offset {
                        IntOffset(
                            (bounds.left - hostOrigin.x).roundToInt(),
                            (bounds.top - hostOrigin.y).roundToInt(),
                        )
                    }
                    .width(with(density) { bounds.width.toDp() })
                    .height(with(density) { bounds.height.toDp() })
                when (style) {
                    SwipeGlassStyle.CLEAR -> {
                        Box(
                            modifier = position
                                .clip(shape)
                                .clearSwipeGlass(backdrop = backdrop, shape = shape)
                                .graphicsLayer { alpha = sheetAlpha },
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            SwipeDeleteLabel(text = label)
                        }
                    }
                    SwipeGlassStyle.FROST -> {
                        Box(
                            modifier = position
                                .clip(shape)
                                .frostedSwipeGlass(backdrop = backdrop, shape = shape)
                                .graphicsLayer { alpha = sheetAlpha },
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            SwipeDeleteLabel(text = label)
                        }
                    }
                    SwipeGlassStyle.SHIMMER -> {
                        val transition = rememberInfiniteTransition(label = "delete-water-shimmer")
                        val shimmer by transition.animateFloat(
                            initialValue = -0.35f,
                            targetValue = 1.35f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 1500, easing = LinearEasing),
                            ),
                            label = "delete-water-shimmer-offset",
                        )
                        Box(
                            modifier = position
                                .clip(shape)
                                .shimmerSwipeGlass(backdrop = backdrop, shape = shape)
                                .graphicsLayer { alpha = sheetAlpha },
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(shape)
                                    .drawWithCache {
                                        val width = size.width
                                        val height = size.height
                                        val center = width * shimmer
                                        val half = width * 0.26f
                                        val sheen = Brush.linearGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.White.copy(alpha = 0.36f),
                                                Color(0x38BFEAFF),
                                                Color.Transparent,
                                            ),
                                            start = Offset(center - half, 0f),
                                            end = Offset(center + half, height),
                                        )
                                        onDrawBehind { drawRect(brush = sheen) }
                                    },
                            )
                            SwipeDeleteLabel(text = label)
                        }
                    }
                    SwipeGlassStyle.DROP -> {
                        val dropShape = RoundedCornerShape(999.dp)
                        Box(
                            modifier = position
                                .clip(shape)
                                .graphicsLayer { alpha = sheetAlpha },
                        ) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        if (isLightTheme) Color(0x0F000000) else Color(0x1AFFFFFF),
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isLightTheme) Color(0x1F000000) else Color(0x40FFFFFF),
                                        shape = shape,
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = if (widthDp > 300.dp) 64.dp else 12.dp)
                                    .height(48.dp)
                                    .clip(dropShape)
                                    .liquidGlassOrb(
                                        backdrop = backdrop,
                                        shape = dropShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                SwipeDeleteLabel(text = label, compact = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeDeleteLabel(
    text: String,
    compact: Boolean = false,
) {
    val labelShadow = if (isLightTheme) {
        null
    } else {
        Shadow(
            color = Color.Black.copy(alpha = 0.42f),
            offset = Offset(0f, 1.5f),
            blurRadius = 5f,
        )
    }
    Row(
        modifier = if (compact) {
            Modifier.padding(horizontal = 18.dp)
        } else {
            Modifier.padding(start = 16.dp, end = 56.dp)
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = "删除",
            tint = Warm,
            modifier = Modifier.size(if (compact) 20.dp else 22.dp),
        )
        Text(
            text = text,
            style = TextStyle(
                color = Warm,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                shadow = labelShadow,
            ),
            maxLines = 1,
        )
    }
}

/**
 * Shows the single permanent-delete confirmation for [state]'s pending item.
 * The suspending [onDelete] call removes the list entry and permanently
 * deletes the cloud file; the dialog closes only after it succeeds.
 */
@Composable
internal fun SwipeDeleteDialogHost(
    state: SwipeDeleteState,
    onDelete: suspend (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val target = state.target ?: return
    DeleteConfirmDialog(
        title = target.title,
        deleting = state.deleting,
        error = state.error,
        onDismiss = { state.dismiss() },
        onConfirm = {
            if (!state.deleting) {
                state.beginCloudDelete()
                scope.launch {
                    try {
                        onDelete(target.id)
                        state.cloudDeleteSucceeded()
                    } catch (cancelled: CancellationException) {
                        state.cloudDeleteFailed("请求已取消")
                        throw cancelled
                    } catch (error: Throwable) {
                        state.cloudDeleteFailed(
                            error.message?.takeIf { it.isNotBlank() } ?: "删除失败，请稍后重试",
                        )
                    }
                }
            }
        },
    )
}
