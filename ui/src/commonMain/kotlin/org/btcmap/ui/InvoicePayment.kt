package org.btcmap.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.btcmap.platform.formatInteger

/** A sat amount with thousands separators, as the Android `d_sat` string shows. */
fun formatSat(sat: Long): String = "${formatInteger(sat)} sat"

data class InvoicePaymentLabels(
    val qrDescription: String,
    val title: String,
    val scan: String,
    val pay: String,
    val copy: String,
    val startOver: String,
)

/** The invoice replaces the order form so its controls start in view. */
@Composable
fun InvoicePayment(
    qr: ImageBitmap,
    labels: InvoicePaymentLabels,
    summary: String,
    onPay: () -> Unit,
    onCopy: () -> Unit,
    onStartOver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MaterialSymbol(
            glyph = "bolt",
            contentDescription = null,
            tint = PlaceColors.amber,
            modifier = Modifier.background(PlaceColors.amberSurface, RoundedCornerShape(16.dp)).padding(12.dp),
        )
        Text(
            text = labels.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        Image(
            bitmap = qr,
            contentDescription = labels.qrDescription,
            modifier = Modifier.size(240.dp).background(Color.White).padding(10.dp),
        )
        Text(
            text = labels.scan,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        PlaceButton(
            label = labels.pay,
            glyph = "account_balance_wallet",
            modifier = Modifier.fillMaxWidth(),
            style = ActionStyle.Primary,
            onClick = onPay,
        )
        PlaceButton(
            label = labels.copy,
            glyph = "content_copy",
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
            onClick = onCopy,
        )
        TextButton(onClick = onStartOver, modifier = Modifier.padding(top = 8.dp)) {
            Text(labels.startOver, color = PlaceColors.accent)
        }
    }
}
