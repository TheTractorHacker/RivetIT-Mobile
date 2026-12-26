package com.foleyit.itflow.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foleyit.itflow.ui.navigation.BottomNavItem
import com.foleyit.itflow.ui.navigation.Screen
import com.foleyit.itflow.ui.theme.Amber
import com.foleyit.itflow.ui.theme.OnAmber
import com.foleyit.itflow.ui.theme.deep

/**
 * RivetIT's R mark, shared by the app bar and authentication screens. Its small accent dot
 * follows the selected theme's secondary color.
 */
@Composable
fun RivetItLogoMark(
    modifier: Modifier = Modifier,
    markColor: Color = Color.White,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension / 24f
        fun px(v: Float) = v * s
        val mark = Path().apply {
            moveTo(px(6.5f), px(19f))
            lineTo(px(6.5f), px(5f))
            lineTo(px(13f), px(5f))
            cubicTo(px(18f), px(5f), px(18f), px(13f), px(13f), px(13f))
            lineTo(px(6.5f), px(13f))
            moveTo(px(12f), px(13f))
            lineTo(px(18f), px(19f))
        }
        drawPath(mark, markColor, style = Stroke(width = px(3f), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color = accentColor, radius = px(1.8f), center = Offset(px(20f), px(19f)))
    }
}

/**
 * The brand's asymmetric "squircle" corner treatment (`30% 30% 30% 10%`) — the signature shape
 * used on the logo tile everywhere it appears (top bar, auth screens, drawer header).
 */
val BrandTileShape: RoundedCornerShape = RoundedCornerShape(
    topStartPercent = 30, topEndPercent = 30, bottomEndPercent = 30, bottomStartPercent = 10,
)

/** Gradient brand tile (primary -> inversePrimary, 135deg) containing the [RivetItLogoMark]. */
@Composable
fun BrandMark(size: Dp, modifier: Modifier = Modifier) {
    // The connected server's uploaded company logo replaces the product mark; no logo (or an older server)
    // keeps the RivetIT tile below. While the cached identity loads we draw nothing, never the wrong brand.
    val brand = com.foleyit.itflow.ui.branding.LocalCompanyBranding.current
    if (brand.loading) { Box(modifier.size(size)); return }
    brand.bitmap?.let { logo ->
        Box(
            modifier.height(size).widthIn(max = size * 2.6f)
                .clip(RoundedCornerShape(size * 0.26f)).background(Color.White).padding(size * 0.08f),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Image(
                logo.asImageBitmap(), brand.name, Modifier.fillMaxHeight(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
        }
        return
    }
    if (brand.fromServer) {
        // Connected to a server with no (or unreadable) logo: the company's own initial, not our mark.
        Box(
            modifier.size(size).clip(BrandTileShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Text(
                brand.name.trim().take(1).uppercase().ifEmpty { "?" },
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = (size.value * 0.45f).sp),
            )
        }
        return
    }
    Box(
        modifier
            .size(size)
            .clip(BrandTileShape)
            .background(
                Brush.linearGradient(
                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.inversePrimary),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        // onPrimary, not a hardcoded white — this gradient is anchored in `primary`, and
        // onPrimary is the role already tuned to contrast against it in both light and dark mode
        // across all 5 seeds (dark-mode primaries in this app are deliberately light/bright, so a
        // fixed white mark would wash out there for several seeds).
        RivetItLogoMark(
            modifier = Modifier.size(size * 0.62f),
            markColor = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/** Small red 8dp dot, top-right of an icon — the unread-notifications indicator. */
@Composable
fun UnreadDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.error)
    )
}

@Composable
private fun DrawerLeadingIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, showDot: Boolean = false) {
    Box {
        Icon(icon, null)
        if (showDot) {
            UnreadDot(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp))
        }
    }
}

private val DrawerItemPadding = Modifier.padding(horizontal = 12.dp)

/**
 * Nav drawer content: header band (avatar + name + email — the app has no separate "role"
 * field on [com.foleyit.itflow.data.api.UserInfo], so email fills that line, same as the
 * account menu it replaces used to show), two grouped item lists, a divider, then Profile /
 * dark-mode row / Sign out pinned at the bottom. Opening a nav item is expected to close the
 * drawer (caller's [onNavigate] should do that); the dark-mode row deliberately does not.
 */
@Composable
fun AppDrawerContent(
    userName: String,
    userEmail: String,
    hasUnreadNotifications: Boolean,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onNavigate: (String) -> Unit,
    onSignOut: () -> Unit,
    capabilities: com.foleyit.itflow.data.Capabilities = com.foleyit.itflow.data.Capabilities.Unrestricted,
    approvalsCount: Int = 0,
    overdueTasks: Int = 0,
) {
    ModalDrawerSheet(modifier = Modifier.width(272.dp).fillMaxHeight()) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            userName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    userName.ifBlank { "Account" }, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1,
                )
                Text(
                    userEmail.ifBlank { "Signed in" }, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1,
                )
            }
        }
        // Scrollable middle section — everything below (Profile/dark-mode/Sign out) must stay
        // pinned and visible even when this list alone is taller than the screen (header + 3 +
        // divider + 6 items comfortably exceeds a typical phone height once you add the pinned
        // section on top; without its own scroll, a plain Column would just clip the overflow
        // instead of scrolling it, silently hiding Sign out on shorter devices).
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(8.dp))

            NavigationDrawerItem(
                label = { Text("Home") }, icon = { DrawerLeadingIcon(Icons.Outlined.Dashboard) },
                selected = false, onClick = { onNavigate(Screen.Dashboard.route) }, modifier = DrawerItemPadding,
            )
            NavigationDrawerItem(
                label = { Text("Search") }, icon = { DrawerLeadingIcon(Icons.Outlined.Search) },
                selected = false, onClick = { onNavigate(Screen.Search.route) }, modifier = DrawerItemPadding,
            )
            NavigationDrawerItem(
                label = { Text("Notifications") },
                icon = { DrawerLeadingIcon(Icons.Outlined.Notifications, hasUnreadNotifications) },
                selected = false, onClick = { onNavigate(Screen.Notifications.route) }, modifier = DrawerItemPadding,
            )
            if (capabilities.canUseApprovals()) {
                val badgeDesc = androidx.compose.ui.res.stringResource(com.foleyit.itflow.R.string.nav_approvals_badge, approvalsCount)
                NavigationDrawerItem(
                    label = { Text(androidx.compose.ui.res.stringResource(com.foleyit.itflow.R.string.nav_approvals)) },
                    icon = { DrawerLeadingIcon(Icons.Outlined.HowToReg) },
                    badge = if (approvalsCount > 0) ({
                        Badge(Modifier.semantics { contentDescription = badgeDesc }) { Text(approvalsCount.toString()) }
                    }) else null,
                    selected = false, onClick = { onNavigate(Screen.Approvals.route) }, modifier = DrawerItemPadding,
                )
            }
            if (capabilities.canRequest()) {
                NavigationDrawerItem(
                    label = { Text(androidx.compose.ui.res.stringResource(com.foleyit.itflow.R.string.nav_new_request)) },
                    icon = { DrawerLeadingIcon(Icons.Outlined.AddTask) },
                    selected = false, onClick = { onNavigate(Screen.Requests.route) }, modifier = DrawerItemPadding,
                )
            }
            if (capabilities.canUseTasks()) {
                val badgeDesc = androidx.compose.ui.res.stringResource(com.foleyit.itflow.R.string.nav_tasks_badge, overdueTasks)
                NavigationDrawerItem(
                    label = { Text(androidx.compose.ui.res.stringResource(com.foleyit.itflow.R.string.nav_my_tasks)) },
                    icon = { DrawerLeadingIcon(Icons.Outlined.Checklist) },
                    badge = if (overdueTasks > 0) ({
                        Badge(containerColor = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { contentDescription = badgeDesc }) {
                            Text(overdueTasks.toString())
                        }
                    }) else null,
                    selected = false, onClick = { onNavigate(Screen.MyTasks.route) }, modifier = DrawerItemPadding,
                )
            }
            if (capabilities.canView(com.foleyit.itflow.data.Capabilities.RMM_ALERTS)) {
                NavigationDrawerItem(
                    label = { Text("Alerts") }, icon = { DrawerLeadingIcon(Icons.Outlined.Warning) },
                    selected = false, onClick = { onNavigate(Screen.Alerts.route) }, modifier = DrawerItemPadding,
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 12.dp))

            if (capabilities.canView(com.foleyit.itflow.data.Capabilities.SUPPORT)) {
                NavigationDrawerItem(
                    label = { Text("Appointments") }, icon = { DrawerLeadingIcon(Icons.Outlined.CalendarMonth) },
                    selected = false, onClick = { onNavigate(Screen.Appointments.route) }, modifier = DrawerItemPadding,
                )
                NavigationDrawerItem(
                    label = { Text("Projects") }, icon = { DrawerLeadingIcon(Icons.Outlined.AccountTree) },
                    selected = false, onClick = { onNavigate(Screen.Projects.route) }, modifier = DrawerItemPadding,
                )
            }
            if (capabilities.canView(com.foleyit.itflow.data.Capabilities.REPORTING)) {
                NavigationDrawerItem(
                    label = { Text("Reports") }, icon = { DrawerLeadingIcon(Icons.Outlined.Assessment) },
                    selected = false, onClick = { onNavigate(Screen.ReportsHub.route) }, modifier = DrawerItemPadding,
                )
            }
            if (capabilities.canView(com.foleyit.itflow.data.Capabilities.KB)) {
                NavigationDrawerItem(
                    label = { Text("Knowledge Base") }, icon = { DrawerLeadingIcon(Icons.AutoMirrored.Outlined.MenuBook) },
                    selected = false, onClick = { onNavigate(Screen.KnowledgeBase.route) }, modifier = DrawerItemPadding,
                )
            }
            if (capabilities.canView(com.foleyit.itflow.data.Capabilities.CREDENTIAL)) {
                NavigationDrawerItem(
                    label = { Text("Credentials") }, icon = { DrawerLeadingIcon(Icons.Outlined.Lock) },
                    selected = false, onClick = { onNavigate(Screen.Credentials.route) }, modifier = DrawerItemPadding,
                )
            }
            if (capabilities.canView(com.foleyit.itflow.data.Capabilities.CLIENT)) {
                NavigationDrawerItem(
                    label = { Text("Contracts") }, icon = { DrawerLeadingIcon(Icons.Outlined.Description) },
                    selected = false, onClick = { onNavigate(Screen.Contracts.route) }, modifier = DrawerItemPadding,
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 12.dp))

        NavigationDrawerItem(
            label = { Text("Profile") }, icon = { DrawerLeadingIcon(Icons.Outlined.Person) },
            selected = false, onClick = { onNavigate(Screen.Profile.route) }, modifier = DrawerItemPadding,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onToggleDarkMode(!isDarkMode) }
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (isDarkMode) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, null)
            Spacer(Modifier.width(20.dp))
            Text("Dark mode", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Switch(checked = isDarkMode, onCheckedChange = onToggleDarkMode)
        }
        NavigationDrawerItem(
            label = { Text("Sign out", color = MaterialTheme.colorScheme.error) },
            icon = { Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = MaterialTheme.colorScheme.error) },
            selected = false, onClick = onSignOut, modifier = DrawerItemPadding,
        )
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * The floating dock: the palette's deep shade, two tabs each side of the amber create button.
 * [onCreate] is null for logins that may not create anything.
 */
@Composable
fun FloatingBottomNavBar(
    items: List<BottomNavItem>,
    isSelected: (BottomNavItem) -> Boolean,
    onSelect: (String) -> Unit,
    onCreate: (() -> Unit)? = null,
    badgeFor: (BottomNavItem) -> Int = { 0 },
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier
                .navigationBarsPadding() // keep the dock (and its labels) clear of the gesture handle
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .height(70.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.deep(),
            shadowElevation = 8.dp,
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val before = (items.size + 1) / 2
                items.take(before).forEach { FloatingNavItem(it, isSelected(it), badgeFor(it)) { onSelect(it.screen.route) } }
                if (onCreate != null) {
                    Surface(
                        onClick = onCreate,
                        shape = RoundedCornerShape(18.dp),
                        color = Amber,
                        contentColor = OnAmber,
                        modifier = Modifier.padding(horizontal = 4.dp).size(52.dp).pressScale(),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Add, "Create", Modifier.size(28.dp))
                        }
                    }
                }
                items.drop(before).forEach { FloatingNavItem(it, isSelected(it), badgeFor(it)) { onSelect(it.screen.route) } }
            }
        }
    }
}

@Composable
private fun RowScope.FloatingNavItem(item: BottomNavItem, selected: Boolean, badge: Int, onClick: () -> Unit) {
    val contentColor = if (selected) Color.White else Color.White.copy(alpha = 0.68f)
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .weight(1f)
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .pressScale(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(width = 44.dp, height = 28.dp).clip(RoundedCornerShape(14.dp))
                .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (selected) item.selectedIcon else item.icon, item.accessibilityLabel,
                tint = contentColor, modifier = Modifier.size(22.dp),
            )
            if (badge > 0) UnreadDot(Modifier.align(Alignment.TopEnd).padding(end = 6.dp))
        }
        Spacer(Modifier.height(2.dp))
        // Fixed-height dock: labels stop scaling past 130% text size (the icon still carries the full name).
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val labelSize = (MaterialTheme.typography.labelSmall.fontSize.value * minOf(fontScale, 1.3f) / fontScale).sp
        Text(
            item.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = labelSize),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
        )
    }
}
