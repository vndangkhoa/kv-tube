package com.kvtube.android

import com.kvtube.android.ui.shouldShowSearchOverlay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchBackNavigationTest {

    @Test
    fun `search overlay hides during Watch or Channel push and restores on pop back to origin`() {
        val homeEntryId = "entry-home-1"
        val watchEntryId = "entry-watch-2"
        val relatedWatchEntryId = "entry-watch-3"
        val channelEntryId = "entry-channel-4"

        assertTrue(shouldShowSearchOverlay(true, homeEntryId, homeEntryId))
        assertFalse(shouldShowSearchOverlay(true, homeEntryId, watchEntryId))
        assertFalse(shouldShowSearchOverlay(true, homeEntryId, relatedWatchEntryId))
        assertFalse(shouldShowSearchOverlay(true, homeEntryId, channelEntryId))

        // Popping back to the entry where search was opened brings the search results back.
        assertTrue(shouldShowSearchOverlay(true, homeEntryId, homeEntryId))

        // Explicitly dismissing search keeps it closed.
        assertFalse(shouldShowSearchOverlay(false, homeEntryId, homeEntryId))
    }
}
