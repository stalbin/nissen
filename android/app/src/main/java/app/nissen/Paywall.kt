package app.nissen

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

const val PRIVACY_URL = "https://stalbin.github.io/nissen/integritet.html"

/** Låssidan när provperioden är slut. */
@Composable
fun LockedScreen(billing: Billing, onSubscribe: () -> Unit) {
    val context = LocalContext.current
    val price by billing.price.collectAsState()
    val message by billing.message.collectAsState()
    val density = LocalDensity.current.density
    val tomte = remember { TomteIcon.bitmap(density * 2.5f).asImageBitmap() }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(tomte, null, Modifier.size(110.dp, 126.dp))
            Text(stringResource(R.string.locked_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.locked_text, price ?: "1 €"), textAlign = TextAlign.Center)
            Button(onSubscribe, Modifier.fillMaxWidth(), enabled = price != null) {
                Text(stringResource(R.string.subscribe) + (price?.let { " · $it" } ?: ""))
            }
            if (message == Billing.Message.UNAVAILABLE || price == null) {
                Text(
                    stringResource(R.string.store_unavailable), style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                stringResource(R.string.terms), style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                TextButton({
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)))
                }) { Text(stringResource(R.string.privacy_link)) }
                TextButton({
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}"),
                        )
                    )
                }) { Text(stringResource(R.string.restore)) }
            }
        }
    }
}
