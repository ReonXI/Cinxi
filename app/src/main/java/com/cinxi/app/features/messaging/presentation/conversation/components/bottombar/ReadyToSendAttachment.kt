@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.messaging.presentation.conversation.components.bottombar

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.utils.getFileName
import com.cinxi.app.core.utils.getMMSSize
import com.cinxi.app.features.messaging.presentation.conversation.components.bubble.ImageAttachment
import com.cinxi.app.features.messaging.presentation.conversation.components.bubble.VideoAttachment

private data class PreviewMetadata(val mime: String, val name: String, val size: String)

private inline fun <T> previewValue(read: () -> T): T? = try {
    read()
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

private val AttachmentTileHeight = 96.dp

@Composable
fun ReadyToSendAttachment(
    modifier: Modifier = Modifier,
    attachment: Uri,
    shape: Shape,
    onRemoveAttachment: () -> Unit
) {

    val context = LocalContext.current
    val fallback = stringResource(R.string.attachment)
    val metadata by androidx.compose.runtime.produceState<PreviewMetadata?>(null, attachment, fallback) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val mime = previewValue { context.contentResolver.getType(attachment) }
                ?: "application/octet-stream"
            if (mime.startsWith("image/") || mime.startsWith("video/")) {
                PreviewMetadata(mime, fallback, "")
            } else {
                val name = com.cinxi.app.features.messaging.data.model.attachmentName(
                    previewValue { attachment.getFileName(context) }, mime, fallback)
                val size = previewValue { context.getMMSSize(attachment) }
                    ?.takeIf { it >= 0 }?.let { Formatter.formatFileSize(context, it) }.orEmpty()
                PreviewMetadata(mime, name, size)
            }
        }
    }
    val preview = metadata

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        when {
            preview == null -> Spacer(Modifier.size(AttachmentTileHeight))
            preview.mime.startsWith("image/") -> {
                ImageAttachment(
                    image = attachment,
                    onHandleConversationActions = {},
                    modifier = Modifier.size(AttachmentTileHeight)
                )
            }

            preview.mime.startsWith("video/") -> {
                VideoAttachment(
                    video = attachment,
                    modifier = Modifier.size(AttachmentTileHeight)
                )
            }

            else -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .size(width = 184.dp, height = AttachmentTileHeight)
                        .padding(start = 12.dp, end = 48.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(MaterialShapes.Circle.toShape())
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.file_filled),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = preview.name,
                            maxLines = 1,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            modifier = Modifier.basicMarquee()
                        )
                        Text(
                            text = preview.size,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        FilledIconButton(
            onClick = onRemoveAttachment,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.close),
                contentDescription = stringResource(R.string.remove_attachment),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun animatedAttachmentShape(
    isFirst: Boolean,
    isLast: Boolean
): Shape {
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    val start by animateDpAsState(if (isFirst) 24.dp else 2.dp, spec)
    val end by animateDpAsState(if (isLast) 24.dp else 2.dp, spec)

    return RoundedCornerShape(
        topStart = start,
        bottomStart = start,
        topEnd = end,
        bottomEnd = end
    )
}
