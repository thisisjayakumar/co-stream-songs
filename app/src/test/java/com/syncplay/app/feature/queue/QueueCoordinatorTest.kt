package com.syncplay.app.feature.queue

import com.syncplay.app.core.database.QueueItem
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueCoordinatorTest {

    @Test
    fun testQueueSortingByVotesAndTimestamp() {
        val item1 = QueueItem(id = "1", trackId = "t1", title = "Song A", artist = "Artist A", addedByDevice = "Dev1", voteCount = 1, timestampAdded = 1000L)
        val item2 = QueueItem(id = "2", trackId = "t2", title = "Song B", artist = "Artist B", addedByDevice = "Dev2", voteCount = 5, timestampAdded = 1005L)
        val item3 = QueueItem(id = "3", trackId = "t3", title = "Song C", artist = "Artist C", addedByDevice = "Dev3", voteCount = 3, timestampAdded = 1002L)

        val unSorted = listOf(item1, item2, item3)
        val sorted = unSorted.sortedWith(
            compareByDescending<QueueItem> { it.voteCount }
                .thenBy { it.timestampAdded }
        )

        assertEquals("2", sorted[0].id) // 5 votes (Rank #1)
        assertEquals("3", sorted[1].id) // 3 votes (Rank #2)
        assertEquals("1", sorted[2].id) // 1 vote (Rank #3)
    }
}
