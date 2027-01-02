package com.mcloudmusic.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Warm orange used for irreversible-action accents in the delete confirmation. */
private val DeleteOrange = Color(0xFFF2A65A)

/**
 * Confirmation dialog offered after the hold-to-delete gesture fires. There is
 * one deletion effect: remove the item from the list and permanently delete its
 * original file from Quark Drive. The extra confirmation prevents an accidental
 * long press from irreversibly deleting cloud content.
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

/** Per-screen state for the hold-to-delete confirmation and cloud request. */
@Stable
internal class DeleteState {
    var target by mutableStateOf<DeleteTarget?>(null)
        private set
    var deleting by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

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
internal fun rememberDeleteState(): DeleteState = remember { DeleteState() }

/**
 * Shows the single permanent-delete confirmation for [state]'s pending item.
 * The suspending [onDelete] call removes the list entry and permanently
 * deletes the cloud file; the dialog closes only after it succeeds.
 */
@Composable
internal fun DeleteDialogHost(
    state: DeleteState,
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
