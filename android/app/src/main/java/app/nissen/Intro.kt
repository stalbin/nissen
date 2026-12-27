package app.nissen

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Välkomstrutan första gången: vad appen gör, provperioden och prenumerationen. */
@Composable
fun WelcomeDialog(price: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.welcome_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.welcome_text, price))
            }
        },
        confirmButton = { Button(onClose) { Text(stringResource(R.string.welcome_ok)) } },
    )
}

/** Introduktionen bakom (i). "Om nissen" visar traditionen och integriteten. */
@Composable
fun GuideDialog(onAbout: () -> Unit, onClose: () -> Unit) {
    val parts = listOf(
        R.string.g_plot_h to R.string.g_plot_t,
        R.string.g_nisse_h to R.string.g_nisse_t,
        R.string.g_trail_h to R.string.g_trail_t,
        R.string.g_close_h to R.string.g_close_t,
        R.string.g_sat_h to R.string.g_sat_t,
        R.string.g_chase_h to R.string.g_chase_t,
        R.string.g_doll_h to R.string.g_doll_t,
        R.string.g_sv_h to R.string.g_sv_t,
        R.string.g_lang_h to R.string.g_lang_t,
    )
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.guide_title)) },
        text = {
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            Box {
                Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((h, t) in parts) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Samma ikon som knappen uppe till höger, så att man ser vilken knapp det gäller
                            val icon = when (h) {
                                R.string.g_doll_h -> "👪"
                                R.string.g_lang_h -> "⚙"
                                else -> null
                            }
                            if (icon != null) Box(
                                Modifier.padding(end = 8.dp).size(36.dp)
                                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Text(icon) }
                            Text(stringResource(h), fontWeight = FontWeight.SemiBold)
                        }
                        Text(stringResource(t), style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(40.dp))
                }
                // Pil nedåt så länge det finns mer att läsa; ett tryck rullar ner en bit
                if (scroll.canScrollForward) FilledTonalButton(
                    { scope.launch { scroll.animateScrollTo(scroll.value + 600) } },
                    Modifier.align(Alignment.BottomCenter).size(48.dp),
                    contentPadding = PaddingValues(0.dp),
                ) { Text("▼", fontSize = 20.sp) }
            }
        },
        dismissButton = { TextButton(onAbout) { Text(stringResource(R.string.about_button)) } },
        confirmButton = { Button(onClose) { Text(stringResource(R.string.guide_ok)) } },
    )
}

/** Kugghjulet: välj språk. Aktiviteten startas om så att alla texter byts. */
@Composable
fun LanguageDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val current = AppLanguage.get(context)
    val choices = listOf("" to stringResource(R.string.system_language)) + AppLanguage.ALL
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.settings_title)) },
        text = {
            Column {
                Text(stringResource(R.string.language), fontWeight = FontWeight.SemiBold)
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    for ((code, name) in choices) Row(
                        Modifier.fillMaxWidth().clickable {
                            onClose()
                            if (code != current) {
                                AppLanguage.set(context, code)
                                (context as? Activity)?.recreate()
                            }
                        }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = code == current, onClick = null)
                        Text(name, Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}

/**
 * Föräldraknappen uppe till höger. Föräldraläget öppnas först när knappen har hållits inne i tre sekunder,
 * så att barnen inte råkar se var dockan är gömd. Ett vanligt tryck visar en påminnelse.
 */
@Composable
fun ParentButton(onHint: () -> Unit, onOpen: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var progress by remember { mutableFloatStateOf(0f) }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) { progress = 0f; return@LaunchedEffect }
        opened = false
        val start = System.currentTimeMillis()
        while (true) {
            progress = ((System.currentTimeMillis() - start) / 3000f).coerceAtMost(1f)
            if (progress >= 1f) { opened = true; onOpen(); return@LaunchedEffect }
            delay(50)
        }
    }
    Box(contentAlignment = Alignment.Center) {
        FilledTonalButton(
            { if (!opened) onHint(); opened = false },
            Modifier.size(44.dp),
            contentPadding = PaddingValues(0.dp),
            interactionSource = source,
        ) { Text("👪") }
        if (pressed) CircularProgressIndicator(progress = { progress }, Modifier.size(44.dp), strokeWidth = 3.dp)
    }
}
