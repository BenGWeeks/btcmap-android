package org.btcmap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.withContext
import org.btcmap.db.table.user.preferredName
import org.btcmap.platform.ioDispatcher

/** Test tags for the claim-area screen and its actions. */
const val AREA_CLAIM_SCREEN_TAG = "area-claim-screen"
const val AREA_CLAIM_ICON_TAG = "area-claim-icon"
const val AREA_CLAIM_SIGN_IN_TAG = "area-claim-sign-in"
const val AREA_CLAIM_SIGNED_IN_TAG = "area-claim-signed-in"
const val AREA_CLAIM_CONTACT_TAG = "area-claim-contact"
const val AREA_CLAIM_TWITTER_TAG = "area-claim-twitter"
const val AREA_CLAIM_EMAIL_TAG = "area-claim-email"

/** The BTC Map community room where area maintainer requests are sent. */
const val AREA_CLAIM_CONTACT_URL = "https://matrix.to/#/#btcmap:matrix.org"

/** The BTC Map account on X, for people without Matrix. */
const val AREA_CLAIM_TWITTER_URL = "https://x.com/btcmap"

/** The BTC Map team's email address, for people without Matrix or X. */
const val AREA_CLAIM_EMAIL_ADDRESS = "support@btcmap.org"

/** The claim-area screen's strings, so the screen stays resource-free. */
data class AreaClaimLabels(
    val title: (areaName: String) -> String,
    val intro: (areaName: String) -> String,
    val stepSignUpTitle: String,
    val stepSignUpBody: String,
    val signIn: String,
    val signedInAs: (name: String) -> String,
    val stepContactTitle: String,
    val stepContactBody: (areaName: String) -> String,
    val contactMatrix: String,
    val contactTwitter: String,
    val contactEmail: String,
    val stepAccessTitle: String,
    val stepAccessBody: String,
)

/**
 * The screen explaining how to claim an area that has no maintainers: create a
 * BTC Map account, contact the team with the username and ask for access, and
 * receive area manager rights for the area.
 *
 * [signedInName] is the current account's preferred name (display name when
 * set, else username), or null when signed out; [onSignIn] opens the sign-in /
 * sign-up form and the contact callbacks open the matching channel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AreaClaimScreen(
    areaName: String,
    signedInName: String?,
    labels: AreaClaimLabels,
    onSignIn: () -> Unit,
    onMatrix: () -> Unit,
    onTwitter: () -> Unit,
    onEmail: () -> Unit,
    modifier: Modifier = Modifier,
    /** The area's square icon, drawn as a round image above the title. */
    iconUrl: String? = null,
) {
    ContentColumn(
        modifier = modifier.testTag(AREA_CLAIM_SCREEN_TAG),
        maxWidth = CONTENT_MAX_WIDTH,
        scroll = true,
        margin = true,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (iconUrl != null) {
                    AsyncImage(
                        model = iconUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .testTag(AREA_CLAIM_ICON_TAG),
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(96.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            MaterialSymbol(glyph = "how_to_reg", contentDescription = null, size = 44.sp)
                        }
                    }
                }
                Text(
                    text = labels.title(areaName),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = labels.intro(areaName),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    ClaimStep(
                        number = "1",
                        title = labels.stepSignUpTitle,
                        body = labels.stepSignUpBody,
                    ) {
                        val name = signedInName?.takeIf { it.isNotBlank() }
                        if (name != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                // Pill-shaped and 48dp tall, matching the Material 3
                                // buttons' minimum touch height in the next step.
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag(AREA_CLAIM_SIGNED_IN_TAG),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = 16.dp),
                                ) {
                                    MaterialSymbol(
                                        glyph = "check_circle",
                                        contentDescription = null,
                                        size = 20.sp,
                                    )
                                    Text(
                                        text = labels.signedInAs(name),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = onSignIn,
                                modifier = Modifier.testTag(AREA_CLAIM_SIGN_IN_TAG),
                            ) {
                                Text(labels.signIn)
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ClaimStep(
                        number = "2",
                        title = labels.stepContactTitle,
                        body = labels.stepContactBody(areaName),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onMatrix,
                                modifier = Modifier.heightIn(min = 48.dp).testTag(AREA_CLAIM_CONTACT_TAG),
                            ) {
                                MaterialSymbol(glyph = "forum", contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(labels.contactMatrix)
                            }
                            FilledTonalButton(
                                onClick = onTwitter,
                                modifier = Modifier.heightIn(min = 48.dp).testTag(AREA_CLAIM_TWITTER_TAG),
                            ) {
                                MaterialSymbol(glyph = "alternate_email", contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(labels.contactTwitter)
                            }
                            OutlinedButton(
                                onClick = onEmail,
                                modifier = Modifier.heightIn(min = 48.dp).testTag(AREA_CLAIM_EMAIL_TAG),
                            ) {
                                MaterialSymbol(glyph = "mail", contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(labels.contactEmail)
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ClaimStep(
                        number = "3",
                        title = labels.stepAccessTitle,
                        body = labels.stepAccessBody,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClaimStep(
    number: String,
    title: String,
    body: String,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(32.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Column(
            modifier = Modifier
                .padding(start = 16.dp)
                .weight(1f),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (action != null) {
                Box(modifier = Modifier.padding(top = 12.dp)) {
                    action()
                }
            }
        }
    }
}

/** The route wrapper: the claim screen under the standard app bar. */
@Composable
internal fun AreaClaimRoute(
    services: AppServices,
    platform: AppPlatform,
    labels: AppLabels,
    route: AppRoute.AreaClaim,
    authReload: Int,
    onBack: () -> Unit,
    onShowAuth: () -> Unit,
) {
    var signedInName by remember(route.areaId, authReload) { mutableStateOf<String?>(null) }
    var iconUrl by remember(route.areaId) { mutableStateOf<String?>(null) }

    LaunchedEffect(route.areaId) {
        val area = withContext(ioDispatcher) { services.db.area.selectById(route.areaId) }
        iconUrl = area?.icon ?: area?.iconWide
    }

    LaunchedEffect(route.areaId, authReload) {
        signedInName = withContext(ioDispatcher) { services.db.user.select()?.preferredName }
    }

    ScreenPage(
        title = labels.areaClaimTitle(route.areaName),
        onBack = onBack,
        backContentDescription = labels.back,
    ) {
        AreaClaimScreen(
            areaName = route.areaName,
            signedInName = signedInName,
            labels = labels.areaClaim,
            onSignIn = onShowAuth,
            onMatrix = { platform.openUrl(AREA_CLAIM_CONTACT_URL) },
            onTwitter = { platform.openUrl(AREA_CLAIM_TWITTER_URL) },
            onEmail = { platform.openEmail(AREA_CLAIM_EMAIL_ADDRESS) },
            iconUrl = iconUrl,
        )
    }
}
