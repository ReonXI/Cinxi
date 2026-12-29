@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.core.ui.components

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.sosauce.cinnamon.R
import coil3.request.crossfade


@Composable
fun DefaultContactIcon(
    modifier: Modifier = Modifier,
    firstLetter: Char?,
    size: Dp = 40.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    contactPfp: Uri? = null,
    shape: Shape = androidx.compose.foundation.shape.CircleShape,
    @DrawableRes icon: Int = R.drawable.person_filled
) {

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                color = color,
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        val directoryIcon = contactPfp?.scheme == "file" && contactPfp.path?.contains("/sender-icons/") == true
        if (firstLetter?.isLetterOrDigit() == true) {
            Text(
                text = firstLetter.uppercase(),
                style = MaterialTheme.typography.titleLargeEmphasized.copy(
                    color = if (color in avatarColors) Color.White else contentColorFor(color),
                    fontSize = (size / 2).value.sp
                )
            )
        } else {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = if (color in avatarColors) Color.White else contentColorFor(color),
                modifier = Modifier.size(size / 2)
            )
        }
        if (contactPfp != null) AsyncImage(
            model = avatarRequest(contactPfp,size),
            contentDescription = null,
            modifier = if (directoryIcon) Modifier.fillMaxSize().background(Color.White).padding(size * 0.19f)
                else Modifier.fillMaxSize(),
            contentScale = if (directoryIcon) ContentScale.Fit else ContentScale.Crop
        )
    }


}

private val avatarColors = listOf(
    Color(0xFF125D48), Color(0xFF8B4A0D), Color(0xFF91363F), Color(0xFF006471),
    Color(0xFF514589), Color(0xFF395C93), Color(0xFF724776), Color(0xFF416339)
)
internal fun contactTint(id: Long): Color = avatarColors[(id.hashCode() and Int.MAX_VALUE) % avatarColors.size]


@Composable
internal fun avatarRequest(uri: Uri, size: Dp): coil3.request.ImageRequest {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
    return androidx.compose.runtime.remember(app,uri,px) {
        coil3.request.ImageRequest.Builder(app).data(uri).size(px,px).crossfade(false).build()
    }
}
