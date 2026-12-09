package app.tea4tea.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val TAB_ROUTES = setOf(Route.Home, Route.Tables, Route.Profile, Route.Settings)

private class Tab(val route: Route, val label: String, val icon: ImageVector)
// null = the raised "+" in the middle
private val TABS = listOf(
    Tab(Route.Home, "Home", Glyph.Home), Tab(Route.Tables, "Tables", Glyph.Tables), null,
    Tab(Route.Profile, "My apps", Glyph.Apps), Tab(Route.Settings, "Settings", Glyph.Settings),
)

/** Rounded bar; the selected tab grows a pill; a raised gradient "+" in the middle hosts a new table. */
@Composable
fun BottomBar(current: Route) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth()) {
        // The top 18dp is see-through so the "+" can rise above the bar while staying tappable.
        Surface(Modifier.fillMaxWidth().padding(top = 18.dp), color = c.surfaceContainer, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            Row(Modifier.navigationBarsPadding().height(68.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TABS.forEach { t ->
                    if (t == null) Spacer(Modifier.weight(1f))
                    else BarItem(t.route == current, t.label, t.icon, Modifier.weight(1f)) { if (t.route != current) Nav.tab(t.route) }
                }
            }
        }
        // Background-coloured ring makes it look cut into the bar.
        Box(Modifier.align(Alignment.TopCenter).size(70.dp).background(c.background, CircleShape), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(56.dp).shadow(8.dp, CircleShape, spotColor = c.primary)
                    .background(Brush.linearGradient(listOf(c.primary, c.tertiary)), CircleShape)
                    .clip(CircleShape).clickable(role = Role.Button, onClickLabel = "New table") { Nav.go(Route.NewTable()) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Add, "New table", Modifier.size(28.dp), tint = c.onPrimary) }
        }
    }
}

@Composable
private fun BarItem(selected: Boolean, label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val width by animateDpAsState(if (selected) 56.dp else 32.dp, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "pill")
    val pill by animateColorAsState(if (selected) c.secondaryContainer else Color.Transparent, label = "pillColor")
    val tint by animateColorAsState(if (selected) c.onSecondaryContainer else c.onSurfaceVariant, label = "tint")
    Column(
        modifier.fillMaxHeight().clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(width, 32.dp).background(pill, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = tint)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = if (selected) c.onSurface else c.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
