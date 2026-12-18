package com.pokerlanka.mixtube.ui.components.shared

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.model.Comment
import com.pokerlanka.mixtube.utils.ForeignLanguage
import com.pokerlanka.mixtube.utils.TranslateIntents

/** "Translate" under a comment in another language, or under every comment where Android can't tell (#892). */
@Composable
internal fun CommentTranslateLink(
    comment: Comment,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (comment.text.isBlank() || !rememberIsForeign(comment)) return
    val context = LocalContext.current
    TranslateLinkText(stringResource(R.string.translate), color, modifier) { TranslateIntents.open(context, comment.text) }
}

@Composable
private fun TranslateLinkText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier =
            modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp),
    )
}

@Composable
private fun rememberIsForeign(comment: Comment): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
    val context = LocalContext.current.applicationContext
    val key = comment.id.ifBlank { comment.text }
    var foreign by remember(key) { mutableStateOf(ForeignLanguage.cached(key)) }
    if (foreign == null) {
        LaunchedEffect(key) { foreign = ForeignLanguage.isForeign(context, key, comment.text) }
    }
    return foreign == true
}
