package com.pokerlanka.mixtube.ui.screens.settings.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.account.YouTubeAccount
import com.pokerlanka.mixtube.ui.components.shared.ChannelAvatarImage

private val CardPadding = 20.dp
private val AvatarSize = 72.dp
private val AvatarIconSize = 36.dp
private val BadgeSize = 24.dp
private val BadgeIconSize = 14.dp

/** Narrower than the default, so "Advanced login" fits in half of a phone-width card. */
private val CardButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/**
 * Who MixTube is signed in as, or that it is not, with the sign-in, sign-out and advanced login
 * actions beneath. [account] is null while signed out.
 */
@Composable
internal fun AccountSummaryCard(
    account: YouTubeAccount?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onAdvancedLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(CardPadding),
            verticalArrangement = Arrangement.spacedBy(CardPadding),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AccountAvatar(account)
                AccountIdentity(account, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onAdvancedLogin,
                    modifier = Modifier.weight(1f),
                    contentPadding = CardButtonPadding,
                ) {
                    CardButtonLabel(stringResource(R.string.youtube_account_advanced_login))
                }
                if (account != null) {
                    FilledTonalButton(
                        onClick = onSignOut,
                        modifier = Modifier.weight(1f),
                        contentPadding = CardButtonPadding,
                        colors =
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                    ) {
                        CardButtonLabel(stringResource(R.string.youtube_account_sign_out))
                    }
                } else {
                    Button(
                        onClick = onSignIn,
                        modifier = Modifier.weight(1f),
                        contentPadding = CardButtonPadding,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Login,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        CardButtonLabel(stringResource(R.string.youtube_account_sign_in_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountAvatar(account: YouTubeAccount?) {
    Box(contentAlignment = Alignment.BottomEnd) {
        Surface(
            modifier = Modifier.size(AvatarSize),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            if (account != null) {
                ChannelAvatarImage(
                    url = account.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.size(AvatarSize).clip(CircleShape),
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = null,
                        modifier = Modifier.size(AvatarIconSize),
                    )
                }
            }
        }
        if (account != null) {
            Surface(
                modifier = Modifier.size(BadgeSize),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(BadgeIconSize),
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountIdentity(
    account: YouTubeAccount?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = account?.name?.takeIf(String::isNotBlank) ?: stringResource(R.string.youtube_account_not_signed_in),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        account?.channelHandle?.takeIf(String::isNotBlank)?.let { handle ->
            Text(
                text = handle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val secondary =
            if (account != null) account.email?.takeIf(String::isNotBlank) else stringResource(R.string.youtube_account_sign_in_summary)
        secondary?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CardButtonLabel(text: String) {
    Text(text = text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
