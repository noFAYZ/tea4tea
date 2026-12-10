package xyz.fayzan.tea4tea.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The credits chip's colour in both themes, same as the web header. */
val Lime = Color(0xFFD9F46A)
val OnLime = Color(0xFF243000)

private class Pack(val credits: Int, val price: Int, val was: Int?, val tag: String)
private val PACKS = listOf(Pack(12, 10, 12, "Popular"), Pack(30, 20, null, "Best value"))

/** Balance + credit packs. ponytail: buying is "soon"; selling credits in-app on Play needs Play Billing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopUpSheet(credits: Int, pending: Int, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var pick by rememberSaveable { mutableIntStateOf(0) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).background(Lime, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Glyph.Coin, null, Modifier.size(26.dp), tint = OnLime)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("$credits", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("credits", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
            if (pending > 0) Surface(Modifier.padding(top = 14.dp).fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = c.surfaceContainerHigh) {
                Text("+$pending on the way · each lands when its test reaches day 14", Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PACKS.forEachIndexed { i, p ->
                    val selected = pick == i
                    val bg by animateColorAsState(if (selected) c.primaryContainer else c.surfaceContainerHigh, label = "pack")
                    Surface(
                        onClick = { pick = i }, Modifier.weight(1f), shape = RoundedCornerShape(22.dp), color = bg,
                        border = if (selected) BorderStroke(2.dp, c.primary) else null,
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(p.tag, style = MaterialTheme.typography.labelSmall, color = c.primary, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("${p.credits}", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(4.dp))
                                Text("credits", Modifier.padding(bottom = 5.dp), style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("$${p.price}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                p.was?.let {
                                    Spacer(Modifier.width(6.dp))
                                    Text("$$it", color = c.onSurfaceVariant, textDecoration = TextDecoration.LineThrough, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = {}, Modifier.fillMaxWidth().height(52.dp), enabled = false) {
                Text("Buy for $${PACKS[pick].price} · soon")
            }
            TextButton(onClick = { onDismiss(); HomeTab.index = 0; Nav.tab(Route.Home) }, Modifier.align(Alignment.CenterHorizontally)) {
                Text("Or earn free credits by testing apps")
            }
        }
    }
}
