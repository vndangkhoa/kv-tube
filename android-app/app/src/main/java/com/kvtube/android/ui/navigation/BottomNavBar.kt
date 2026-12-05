package com.kvtube.android.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kvtube.android.R
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.components.NavRailWidthDp
import com.kvtube.android.ui.components.SidebarExpandedWidthDp
import com.kvtube.android.ui.theme.AstryxRadius
import com.kvtube.android.ui.theme.KVTubeTheme
import com.kvtube.android.ui.theme.LocalAstryx
import com.kvtube.android.ui.theme.LocalIsDarkGlassTheme
import com.kvtube.android.ui.theme.LocalReduceMotion
import com.kvtube.android.ui.theme.appleHoverFocus
import com.kvtube.android.ui.theme.liquidGlassFloating
import kotlin.math.roundToInt

// YouTube Shorts Icon Vector
val ShortsFilledIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ShortsFilled",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(10f, 14.65f)
            lineTo(15f, 12f)
            lineTo(10f, 9.35f)
            close()
            moveTo(17.77f, 10.32f)
            curveToRelative(-0.77f, -0.32f, -1.2f, -0.59f, -1.2f, -0.59f)
            reflectiveCurveToRelative(0.7f, -0.37f, 0.99f, -0.57f)
            curveToRelative(1.19f, -0.83f, 1.6f, -2.43f, 0.95f, -3.71f)
            curveToRelative(-0.64f, -1.29f, -2.15f, -1.82f, -3.47f, -1.23f)
            lineToRelative(-7.1f, 3.16f)
            curveTo(6.87f, 7.82f, 6.27f, 8.87f, 6.34f, 10f)
            curveToRelative(0.07f, 1.13f, 0.77f, 2.08f, 1.84f, 2.47f)
            curveToRelative(0.77f, 0.32f, 1.2f, 0.59f, 1.2f, 0.59f)
            reflectiveCurveToRelative(-0.7f, 0.37f, -0.99f, 0.57f)
            curveToRelative(-1.19f, 0.83f, -1.6f, 2.43f, -0.95f, 3.71f)
            curveToRelative(0.64f, 1.29f, 2.15f, 1.82f, 3.47f, 1.23f)
            lineToRelative(7.1f, -3.16f)
            curveToRelative(1.07f, -0.47f, 1.67f, -1.52f, 1.6f, -2.65f)
            curveToRelative(-0.07f, -1.13f, -0.77f, -2.08f, -1.84f, -2.44f)
            close()
        }
    }.build()
}

val ShortsOutlinedIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ShortsOutlined",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(10f, 14.65f)
            lineTo(15f, 12f)
            lineTo(10f, 9.35f)
            close()
            moveTo(17.77f, 10.32f)
            curveToRelative(-0.77f, -0.32f, -1.2f, -0.59f, -1.2f, -0.59f)
            reflectiveCurveToRelative(0.7f, -0.37f, 0.99f, -0.57f)
            curveToRelative(1.19f, -0.83f, 1.6f, -2.43f, 0.95f, -3.71f)
            curveToRelative(-0.64f, -1.29f, -2.15f, -1.82f, -3.47f, -1.23f)
            lineToRelative(-7.1f, 3.16f)
            curveTo(6.87f, 7.82f, 6.27f, 8.87f, 6.34f, 10f)
            curveToRelative(0.07f, 1.13f, 0.77f, 2.08f, 1.84f, 2.47f)
            curveToRelative(0.77f, 0.32f, 1.2f, 0.59f, 1.2f, 0.59f)
            reflectiveCurveToRelative(-0.7f, 0.37f, -0.99f, 0.57f)
            curveToRelative(-1.19f, 0.83f, -1.6f, 2.43f, -0.95f, 3.71f)
            curveToRelative(0.64f, 1.29f, 2.15f, 1.82f, 3.47f, 1.23f)
            lineToRelative(7.1f, -3.16f)
            curveToRelative(1.07f, -0.47f, 1.67f, -1.52f, 1.6f, -2.65f)
            curveToRelative(-0.07f, -1.13f, -0.77f, -2.08f, -1.84f, -2.44f)
            close()
        }
    }.build()
}

data class BottomNavItem(
    val route: String,
    val label: String,
    val shortLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val bottomNavItems = listOf(
    BottomNavItem(
        route = Screen.Home.route,
        label = "Home",
        shortLabel = "Home",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    BottomNavItem(
        route = Screen.Shorts.route,
        label = "Shorts",
        shortLabel = "Shorts",
        selectedIcon = ShortsFilledIcon,
        unselectedIcon = ShortsOutlinedIcon
    ),
    BottomNavItem(
        route = Screen.Subscriptions.route,
        label = "Subscriptions",
        shortLabel = "Subs",
        selectedIcon = Icons.Filled.Subscriptions,
        unselectedIcon = Icons.Outlined.Subscriptions
    ),
    BottomNavItem(
        route = Screen.Library.route,
        label = "Library",
        shortLabel = "Library",
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person
    )
)

/**
 * Tab tap behaviour shared by [BottomNavBar], [AppNavigationRail], and [AppNavigationSidebar]:
 * reselect resets the tab, otherwise pop back to it or navigate to it.
 */
fun handleNavTabClick(
    navController: NavController,
    route: String,
    currentRoute: String?,
    onTabClick: (String) -> Unit
) {
    onTabClick(route)
    if (currentRoute?.startsWith(route) == true) {
        TabReselect.notify(route)
    } else if (navController.popBackStack(route, inclusive = false)) {
        // Jump back to existing stack root
    } else {
        navController.navigate(route) {
            popUpTo(Screen.Home.route)
            launchSingleTop = true
        }
    }
}

private fun activeTopLevelTabIndex(currentRoute: String?): Int = when {
    currentRoute?.startsWith(Screen.Shorts.route) == true -> 1
    currentRoute == Screen.Subscriptions.route -> 2
    currentRoute?.startsWith(Screen.Library.route) == true ||
        currentRoute == Screen.History.route ||
        currentRoute == Screen.Downloads.route ||
        currentRoute == Screen.Settings.route -> 3
    else -> 0
}

/** Icon + 11sp label (+ download badge) shared by bottom dock and rail items. */
@Composable
private fun NavItemVisual(
    item: BottomNavItem,
    selected: Boolean,
    activeDownloadsCount: Int,
    modifier: Modifier = Modifier,
    showIconPill: Boolean = true,
    useShortLabel: Boolean = true
) {
    val tokens = LocalAstryx.current
    val isDarkGlass = LocalIsDarkGlassTheme.current
    val itemColor = if (selected) tokens.textPrimary else tokens.textSecondary
    val iconTint = if (selected) tokens.accentCrimsonTint else tokens.textSecondary
    val iconVector = if (selected) item.selectedIcon else item.unselectedIcon
    val activePillColor = if (isDarkGlass) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            if (showIconPill) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) activePillColor else Color.Transparent)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = item.label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = iconVector,
                    contentDescription = item.label,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            if (item.route == Screen.Library.route && activeDownloadsCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = tokens.accentCrimsonFill,
                    modifier = Modifier
                        .height(16.dp)
                        .then(
                            if (showIconPill) {
                                Modifier.offset(x = (-2).dp, y = (-2).dp)
                            } else {
                                Modifier.offset(x = 10.dp, y = (-4).dp)
                            }
                        )
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeDownloadsCount.toString(),
                            color = Color.White,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = if (useShortLabel) item.shortLabel else item.label,
            color = itemColor,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BottomNavBar(
    navController: NavController,
    activeDownloadsCount: Int = 0,
    modifier: Modifier = Modifier,
    onSearchClick: () -> Unit = {},
    onTabClick: (String) -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    BottomNavBarContent(
        currentRoute = currentRoute,
        activeDownloadsCount = activeDownloadsCount,
        onNavigate = { route -> handleNavTabClick(navController, route, currentRoute, onTabClick) },
        onSearchClick = onSearchClick,
        modifier = modifier
    )
}

/**
 * iOS 26 Liquid Glass floating tab bar dock + detached trailing Search orb.
 */
@Composable
fun BottomNavBarContent(
    currentRoute: String?,
    activeDownloadsCount: Int = 0,
    onNavigate: (String) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    val isDarkGlass = LocalIsDarkGlassTheme.current
    val reduceMotion = LocalReduceMotion.current
    val activeIndex = activeTopLevelTabIndex(currentRoute)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(min = 248.dp, max = 304.dp)
                .height(60.dp)
                .liquidGlassFloating(shape = CircleShape)
                .padding(4.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val tabCount = bottomNavItems.size
                val tabWidth = maxWidth / tabCount
                val density = LocalDensity.current
                val tabWidthPx = with(density) { tabWidth.toPx() }.coerceAtLeast(1f)

                var isDragging by remember { mutableStateOf(false) }
                var dragPos by remember { mutableFloatStateOf(activeIndex.toFloat()) }

                val animatedPos = if (reduceMotion) {
                    if (isDragging) dragPos else activeIndex.toFloat()
                } else {
                    val anim by animateFloatAsState(
                        targetValue = if (isDragging) dragPos else activeIndex.toFloat(),
                        animationSpec = if (isDragging) {
                            spring(dampingRatio = 0.85f, stiffness = 1400f)
                        } else {
                            spring(dampingRatio = 0.76f, stiffness = 420f)
                        },
                        label = "navGlassSlide"
                    )
                    anim
                }

                val pillScale = if (reduceMotion) {
                    1f
                } else {
                    val scale by animateFloatAsState(
                        targetValue = if (isDragging) 1.05f else 1.0f,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
                        label = "navGlassScale"
                    )
                    scale
                }

                val lensBrush = if (isDarkGlass) {
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.22f),
                        0.5f to Color.White.copy(alpha = 0.11f),
                        1f to Color.White.copy(alpha = 0.08f)
                    )
                } else {
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.06f),
                        0.5f to Color.Black.copy(alpha = 0.08f),
                        1f to Color.Black.copy(alpha = 0.10f)
                    )
                }
                val lensBorderBrush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDarkGlass) 0.36f else 0.90f),
                        Color.White.copy(alpha = if (isDarkGlass) 0.08f else 0.20f)
                    )
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(currentRoute, tabWidthPx) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    dragPos = ((offset.x / tabWidthPx) - 0.5f)
                                        .coerceIn(0f, (tabCount - 1).toFloat())
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragPos = ((change.position.x / tabWidthPx) - 0.5f)
                                        .coerceIn(0f, (tabCount - 1).toFloat())
                                },
                                onDragEnd = {
                                    isDragging = false
                                    val target = dragPos.roundToInt().coerceIn(0, tabCount - 1)
                                    onNavigate(bottomNavItems[target].route)
                                },
                                onDragCancel = { isDragging = false }
                            )
                        }
                ) {
                    // Sliding Liquid Glass lens pill
                    Box(
                        modifier = Modifier
                            .width(tabWidth)
                            .fillMaxHeight()
                            .offset { IntOffset((animatedPos * tabWidthPx).roundToInt(), 0) }
                            .graphicsLayer {
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .clip(CircleShape)
                            .background(lensBrush)
                            .border(0.75.dp, lensBorderBrush, CircleShape)
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val highlightedIdx = if (isDragging) dragPos.roundToInt() else activeIndex
                        bottomNavItems.forEachIndexed { idx, item ->
                            NavItemVisual(
                                item = item,
                                selected = idx == highlightedIdx,
                                activeDownloadsCount = activeDownloadsCount,
                                showIconPill = false,
                                useShortLabel = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        onNavigate(item.route)
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Detached Search Liquid Glass Orb (iOS 26 thumb-zone Search button)
        Surface(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .liquidGlassFloating(shape = CircleShape)
                .appleHoverFocus(CircleShape)
                .clickable(onClick = onSearchClick),
            shape = CircleShape,
            color = Color.Transparent
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
    }
}

/**
 * Floating Liquid Glass navigation rail for Foldables (600–839dp) and collapsed Tablet/Desktop.
 */
@Composable
fun AppNavigationRail(
    navController: NavController,
    activeDownloadsCount: Int = 0,
    modifier: Modifier = Modifier,
    showExpandSidebarButton: Boolean = false,
    onExpandSidebar: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onTabClick: (String) -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    AppNavigationRailContent(
        currentRoute = currentRoute,
        activeDownloadsCount = activeDownloadsCount,
        showExpandSidebarButton = showExpandSidebarButton,
        onExpandSidebar = onExpandSidebar,
        onNavigate = { route -> handleNavTabClick(navController, route, currentRoute, onTabClick) },
        onSearchClick = onSearchClick,
        modifier = modifier
    )
}

@Composable
fun AppNavigationRailContent(
    currentRoute: String?,
    activeDownloadsCount: Int = 0,
    showExpandSidebarButton: Boolean = false,
    onExpandSidebar: () -> Unit = {},
    onNavigate: (String) -> Unit,
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    val railShape = RoundedCornerShape(24.dp)
    val selectedIdx = activeTopLevelTabIndex(currentRoute)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .only(WindowInsetsSides.Start + WindowInsetsSides.Top + WindowInsetsSides.Bottom)
                    .union(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
            )
            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .width((NavRailWidthDp - 10).dp)
                .fillMaxHeight()
                .clip(railShape)
                .liquidGlassFloating(shape = railShape, blurDp = 28.dp)
                .padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showExpandSidebarButton) {
                IconButton(
                    onClick = onExpandSidebar,
                    modifier = Modifier
                        .size(44.dp)
                        .appleHoverFocus(CircleShape)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_splash_logo),
                        contentDescription = "Expand sidebar",
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            IconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(tokens.neutralFill)
                    .appleHoverFocus(CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            bottomNavItems.forEachIndexed { idx, item ->
                val selected = idx == selectedIdx
                NavItemVisual(
                    item = item,
                    selected = selected,
                    activeDownloadsCount = activeDownloadsCount,
                    useShortLabel = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .appleHoverFocus(RoundedCornerShape(14.dp))
                        .clickable { onNavigate(item.route) }
                        .padding(vertical = 6.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Spacer(modifier = Modifier.height(10.dp))

            val settingsSelected = currentRoute == Screen.Settings.route
            IconButton(
                onClick = { onNavigate(Screen.Settings.route) },
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .appleHoverFocus(CircleShape)
            ) {
                Icon(
                    imageVector = if (settingsSelected) Icons.Filled.Settings else Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    tint = if (settingsSelected) tokens.accentCrimsonTint else tokens.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Collapsible Liquid Glass Sidebar for Tablet (>= 840dp) and Desktop (>= 1200dp).
 * Strictly follows Apple HIG: 2-level hierarchy, Preferences grouped directly below Library
 * (never pinned to the bottom edge).
 */
@Composable
fun AppNavigationSidebar(
    navController: NavController,
    activeDownloadsCount: Int = 0,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    onTabClick: (String) -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    AppNavigationSidebarContent(
        currentRoute = currentRoute,
        activeDownloadsCount = activeDownloadsCount,
        onNavigate = { route -> handleNavTabClick(navController, route, currentRoute, onTabClick) },
        onCollapse = onCollapse,
        modifier = modifier
    )
}

@Composable
fun AppNavigationSidebarContent(
    currentRoute: String?,
    activeDownloadsCount: Int = 0,
    onNavigate: (String) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAstryx.current
    val sidebarShape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .only(WindowInsetsSides.Start + WindowInsetsSides.Top + WindowInsetsSides.Bottom)
                    .union(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
            )
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .width((SidebarExpandedWidthDp - 12).dp)
                .fillMaxHeight()
                .clip(sidebarShape)
                .liquidGlassFloating(shape = sidebarShape, blurDp = 30.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            // App identity header + Collapse button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_splash_logo),
                    contentDescription = null,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "KV-Tube",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier
                        .size(44.dp)
                        .appleHoverFocus(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MenuOpen,
                        contentDescription = "Collapse sidebar",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            SidebarSectionLabel("DISCOVER")
            SidebarNavRow(
                label = "Home",
                icon = Icons.Outlined.Home,
                selectedIcon = Icons.Filled.Home,
                selected = currentRoute == Screen.Home.route || currentRoute == null,
                onClick = { onNavigate(Screen.Home.route) }
            )
            SidebarNavRow(
                label = "Shorts",
                icon = ShortsOutlinedIcon,
                selectedIcon = ShortsFilledIcon,
                selected = currentRoute == Screen.Shorts.route,
                onClick = { onNavigate(Screen.Shorts.route) }
            )
            SidebarNavRow(
                label = "Subscriptions",
                icon = Icons.Outlined.Subscriptions,
                selectedIcon = Icons.Filled.Subscriptions,
                selected = currentRoute == Screen.Subscriptions.route,
                onClick = { onNavigate(Screen.Subscriptions.route) }
            )

            Spacer(modifier = Modifier.height(16.dp))

            SidebarSectionLabel("LIBRARY")
            SidebarNavRow(
                label = "Overview",
                icon = Icons.Outlined.Person,
                selectedIcon = Icons.Filled.Person,
                selected = currentRoute == Screen.Library.route,
                onClick = { onNavigate(Screen.Library.route) }
            )
            SidebarNavRow(
                label = "Watch History",
                icon = Icons.Outlined.History,
                selectedIcon = Icons.Filled.History,
                selected = currentRoute == Screen.History.route,
                onClick = { onNavigate(Screen.History.route) }
            )
            SidebarNavRow(
                label = "Downloads",
                icon = Icons.Outlined.Download,
                selectedIcon = Icons.Filled.Download,
                selected = currentRoute == Screen.Downloads.route,
                badgeCount = activeDownloadsCount,
                onClick = { onNavigate(Screen.Downloads.route) }
            )

            Spacer(modifier = Modifier.height(16.dp))

            SidebarSectionLabel("PREFERENCES")
            SidebarNavRow(
                label = "Settings",
                icon = Icons.Outlined.Settings,
                selectedIcon = Icons.Filled.Settings,
                selected = currentRoute == Screen.Settings.route,
                onClick = { onNavigate(Screen.Settings.route) }
            )
        }
    }
}

@Composable
private fun SidebarSectionLabel(text: String) {
    val tokens = LocalAstryx.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp
        ),
        color = tokens.textTertiary,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun SidebarNavRow(
    label: String,
    icon: ImageVector,
    selectedIcon: ImageVector,
    selected: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val tokens = LocalAstryx.current
    val isDarkGlass = LocalIsDarkGlassTheme.current
    val rowShape = RoundedCornerShape(AstryxRadius.element)
    val bgColor = when {
        selected && isDarkGlass -> Color.White.copy(alpha = 0.13f)
        selected && !isDarkGlass -> Color.Black.copy(alpha = 0.08f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(vertical = 1.dp)
            .clip(rowShape)
            .background(bgColor)
            .then(
                if (selected) Modifier.border(0.5.dp, tokens.border, rowShape)
                else Modifier
            )
            .appleHoverFocus(rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else icon,
            contentDescription = null,
            tint = if (selected) tokens.accentCrimsonTint else tokens.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) tokens.textPrimary else tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badgeCount > 0) {
            Surface(
                shape = CircleShape,
                color = tokens.accentCrimsonFill
            ) {
                Text(
                    text = badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

// ---- Previews: navigation chrome per window width class ----

@Composable
private fun NavChromePreview(widthClass: WidthClass) {
    KVTubeTheme {
        val navController = rememberNavController()
        if (widthClass.isCompact) {
            Column(modifier = Modifier.fillMaxSize().background(LocalAstryx.current.backgroundBody)) {
                Box(modifier = Modifier.weight(1f))
                BottomNavBar(navController = navController, modifier = Modifier.padding(bottom = 12.dp))
            }
        } else if (widthClass == WidthClass.Medium) {
            Row(modifier = Modifier.fillMaxSize().background(LocalAstryx.current.backgroundBody)) {
                AppNavigationRail(navController = navController)
                Box(modifier = Modifier.weight(1f))
            }
        } else {
            Row(modifier = Modifier.fillMaxSize().background(LocalAstryx.current.backgroundBody)) {
                AppNavigationSidebar(navController = navController, onCollapse = {})
                Box(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Preview(name = "Compact", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun NavChromeCompactPreview() = NavChromePreview(WidthClass.Compact)

@Preview(name = "Medium", widthDp = 700, heightDp = 900, showBackground = true)
@Composable
private fun NavChromeMediumPreview() = NavChromePreview(WidthClass.Medium)

@Preview(name = "Expanded", widthDp = 1100, heightDp = 800, showBackground = true)
@Composable
private fun NavChromeExpandedPreview() = NavChromePreview(WidthClass.Expanded)
