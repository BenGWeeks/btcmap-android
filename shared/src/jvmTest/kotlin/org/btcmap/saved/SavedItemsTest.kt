package org.btcmap.saved

import org.btcmap.db.table.user.SavedItem
import org.junit.Assert
import org.junit.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

class SavedItemsTest {
    @Test
    fun concurrentTogglesJoinByPlaceAndOtherPlacesStillSave() = runBlocking {
        val writes = PlaceWrites<Long, String>()
        val release = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val first = async { writes.run(1) { started.complete(Unit); release.await(); "first" } }
        started.await()
        val duplicate = async { writes.run(1) { error("second toggle") } }
        val other = async { writes.run(2) { "second" } }
        yield()
        Assert.assertFalse(other.isCompleted)
        release.complete(Unit)
        Assert.assertEquals("first", first.await())
        Assert.assertEquals("first", duplicate.await())
        Assert.assertEquals("second", other.await())
        Assert.assertEquals("later", writes.run(1) { "later" })
    }

    @Test
    fun failedToggleCanBeRetried() = runBlocking {
        val writes = PlaceWrites<Long, Boolean>()
        Assert.assertTrue(runCatching { writes.run(1) { error("offline") } }.isFailure)
        Assert.assertTrue(writes.run(1) { true })
    }

    @Test
    fun repeatedIdsKeepFirstPositionAndDoNotMergeDifferentPlacesWithTheSameName() {
        val cafe = SavedItem(1, "Cafe")
        val merged = listOf(cafe).withIds(listOf(2L, 2L, 1L, 2L, 1L), mapOf(2L to "Cafe"))
        Assert.assertEquals(listOf(SavedItem(2, "Cafe"), cafe), merged)
    }


    @Test
    fun withIds_keepsCachedNamesAndServerOrder() {
        val cached = listOf(SavedItem(id = 1, name = "One"), SavedItem(id = 2, name = "Two"))

        val merged = cached.withIds(listOf(2L, 1L))

        Assert.assertEquals(
            listOf(SavedItem(id = 2, name = "Two"), SavedItem(id = 1, name = "One")),
            merged,
        )
    }

    @Test
    fun withIds_namesAnAddedIdFromTheMap() {
        val cached = listOf(SavedItem(id = 1, name = "One"))

        val merged = cached.withIds(listOf(1L, 7L), addedNames = mapOf(7L to "Seven"))

        Assert.assertEquals(
            listOf(SavedItem(id = 1, name = "One"), SavedItem(id = 7, name = "Seven")),
            merged,
        )
    }

    @Test
    fun withIds_returnsNullForAnIdNeitherCachedNorNamed() {
        val cached = listOf(SavedItem(id = 1, name = "One"))

        val merged = cached.withIds(listOf(1L, 99L), addedNames = mapOf(7L to "Seven"))

        Assert.assertNull(merged)
    }

    @Test
    fun withIds_returnsNullWhenTheAddedNameIsBlank() {
        val cached = listOf(SavedItem(id = 1, name = "One"))

        val merged = cached.withIds(listOf(1L, 7L), addedNames = mapOf(7L to "  "))

        Assert.assertNull(merged)
    }

    @Test
    fun withIds_ignoresAnAddedNameForAnIdAlreadyCached() {
        val cached = listOf(SavedItem(id = 1, name = "Cached"))

        val merged = cached.withIds(listOf(1L), addedNames = mapOf(1L to "Server"))

        Assert.assertEquals(listOf(SavedItem(id = 1, name = "Cached")), merged)
    }

    @Test
    fun withIds_returnsEmptyListWhenNothingIsSaved() {
        val cached = listOf(SavedItem(id = 1, name = "One"))

        val merged = cached.withIds(emptyList())

        Assert.assertEquals(emptyList<SavedItem>(), merged)
    }
}
