package com.kvtube.android

import com.kvtube.android.ui.adaptive.DeviceFormFactor
import com.kvtube.android.ui.adaptive.FoldPosture
import com.kvtube.android.ui.adaptive.NavigationLayout
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.adaptive.computeWindowState
import com.kvtube.android.ui.components.SidebarExpandedWidthDp
import com.kvtube.android.ui.components.videoGridColumnCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowStateTest {

    @Test
    fun compactPhoneUsesSingleColumnAndBottomBar() {
        val state = computeWindowState(widthDp = 390, heightDp = 844)
        assertTrue(state.isCompact)
        assertEquals(WidthClass.Compact, state.widthClass)
        assertEquals(DeviceFormFactor.Mobile, state.formFactor)
        assertEquals(NavigationLayout.BottomTabBar, state.navigationLayout)
        assertFalse(state.useNavigationRail)
        assertFalse(state.isFoldablePortraitWatch)
        assertFalse(state.isLandscapeTwoPaneWatch)
        assertEquals(1, videoGridColumnCount(state))
    }

    @Test
    fun foldablePortraitUsesMediumWidthNavRailTwoColumnsAndPortraitWatch() {
        val state = computeWindowState(widthDp = 736, heightDp = 883)
        assertEquals(WidthClass.Medium, state.widthClass)
        assertEquals(DeviceFormFactor.Foldable, state.formFactor)
        assertEquals(NavigationLayout.NavigationRail, state.navigationLayout)
        assertFalse(state.isLandscape)
        assertTrue(state.useNavigationRail)
        assertTrue(state.isFoldablePortraitWatch)
        assertFalse(state.isLandscapeTwoPaneWatch)
        assertEquals(2, videoGridColumnCount(state))
    }

    @Test
    fun foldableLandscapeUsesNavRailTwoPaneWatchAndThreeColumns() {
        val state = computeWindowState(widthDp = 883, heightDp = 736)
        assertEquals(WidthClass.Expanded, state.widthClass)
        assertEquals(DeviceFormFactor.Tablet, state.formFactor)
        assertEquals(NavigationLayout.CollapsibleSidebar, state.navigationLayout)
        assertTrue(state.isLandscape)
        assertTrue(state.useNavigationRail)
        assertFalse(state.isFoldablePortraitWatch)
        assertTrue(state.isLandscapeTwoPaneWatch)
        assertEquals(3, videoGridColumnCount(state))
    }

    @Test
    fun portraitTabletEnablesNavRailAndTwoColumns() {
        val state = computeWindowState(widthDp = 800, heightDp = 1280)
        assertEquals(WidthClass.Medium, state.widthClass)
        assertEquals(DeviceFormFactor.Foldable, state.formFactor)
        assertFalse(state.isLandscape)
        assertTrue(state.useNavigationRail)
        assertEquals(2, videoGridColumnCount(state))
    }

    @Test
    fun largeTabletLandscapeEnablesSidebarAndThreeColumns() {
        val state = computeWindowState(widthDp = 1138, heightDp = 711)
        assertEquals(WidthClass.Expanded, state.widthClass)
        assertEquals(DeviceFormFactor.Tablet, state.formFactor)
        assertEquals(NavigationLayout.CollapsibleSidebar, state.navigationLayout)
        assertTrue(state.sidebarExpandedByDefault)
        assertTrue(state.isLandscape)
        assertTrue(state.useNavigationRail)
        assertTrue(state.isLandscapeTwoPaneWatch)
        assertEquals(3, videoGridColumnCount(state))
    }

    @Test
    fun desktopWindowUsesCollapsibleSidebarAndMultiColumnGrid() {
        val state = computeWindowState(widthDp = 1440, heightDp = 900)
        assertEquals(DeviceFormFactor.Desktop, state.formFactor)
        assertEquals(NavigationLayout.CollapsibleSidebar, state.navigationLayout)
        assertTrue(state.isDesktop)
        assertTrue(state.sidebarExpandedByDefault)
        assertTrue(state.useNavigationRail)
        assertEquals(4, videoGridColumnCount(state))
        assertEquals(3, videoGridColumnCount(state, navChromeWidthDp = SidebarExpandedWidthDp))
    }

    @Test
    fun tabletopPostureCapturesHorizontalHingeMetrics() {
        val state = computeWindowState(
            widthDp = 883,
            heightDp = 736,
            isHalfOpened = true,
            isHorizontalHinge = true,
            hingeTopDp = 360f,
            hingeHeightDp = 12f
        )
        assertTrue(state.isTabletop)
        assertEquals(FoldPosture.Tabletop, state.foldPosture)
        assertEquals(DeviceFormFactor.Foldable, state.formFactor)
        assertFalse(state.sidebarExpandedByDefault)
        assertEquals(360f, state.hingeTopDp, 0.01f)
        assertEquals(12f, state.hingeHeightDp, 0.01f)
    }

    @Test
    fun bookPostureCapturesVerticalHingeAndUsesTwoPaneWatch() {
        val state = computeWindowState(
            widthDp = 736,
            heightDp = 883,
            isHalfOpened = true,
            isHorizontalHinge = false,
            hingeStartDp = 420f,
            hingeWidthDp = 8f
        )
        assertTrue(state.isBook)
        assertEquals(FoldPosture.Book, state.foldPosture)
        assertEquals(DeviceFormFactor.Foldable, state.formFactor)
        assertEquals(2, videoGridColumnCount(state))
        assertTrue(state.isLandscapeTwoPaneWatch)
        assertFalse(state.isFoldablePortraitWatch)
        assertEquals(420f, state.hingeStartDp, 0.01f)
        assertEquals(8f, state.hingeWidthDp, 0.01f)
    }
}
