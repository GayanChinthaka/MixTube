package com.pokerlanka.mixtube.ui.screens.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.update.NoteSpan
import com.pokerlanka.mixtube.data.update.NoteText
import com.pokerlanka.mixtube.data.update.ReleaseNotes

private val CardPadding = 20.dp
private val BlockSpacing = 16.dp
private val LineSpacing = 8.dp

/** The release notes in one card: the intro paragraphs, then each section under its heading. */
@Composable
internal fun ReleaseNotesCard(
    notes: ReleaseNotes,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(CardPadding), verticalArrangement = Arrangement.spacedBy(BlockSpacing)) {
            Text(
                text = stringResource(R.string.update_release_notes_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (notes.intro.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(LineSpacing)) {
                    notes.intro.forEach { NoteParagraph(it) }
                }
            }
            notes.sections.forEachIndexed { index, section ->
                if (index > 0 || notes.intro.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(LineSpacing)) {
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    section.items.forEach { NoteParagraph(it) }
                }
            }
        }
    }
}

@Composable
private fun NoteParagraph(text: NoteText) {
    val linkColor = MaterialTheme.colorScheme.primary
    Text(
        text = text.toAnnotated(linkColor),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun NoteText.toAnnotated(linkColor: Color): AnnotatedString =
    buildAnnotatedString {
        spans.forEach { span ->
            when (span) {
                is NoteSpan.Plain -> {
                    append(span.text)
                }

                is NoteSpan.Strong -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) }
                }

                is NoteSpan.Link -> {
                    val style = TextLinkStyles(SpanStyle(color = linkColor, fontWeight = FontWeight.Medium))
                    withLink(LinkAnnotation.Url(span.url, style)) { append(span.text) }
                }
            }
        }
    }
