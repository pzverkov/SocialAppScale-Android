package com.pzverkov.socialapp.feature.itemlist.data

import com.pzverkov.socialapp.core.model.ErrorType
import com.pzverkov.socialapp.core.domain.NetworkResult
import com.pzverkov.socialapp.feature.itemlist.data.dto.ItemDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.SocketTimeoutException
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import kotlin.coroutines.cancellation.CancellationException

class ItemRepositoryImplTest {

    private lateinit var fakeApi: FakeSocialAppApi
    private lateinit var repository: ItemRepositoryImpl

    @get:Rule
    val folder = TemporaryFolder()

    @Before
    fun setup() {
        fakeApi = FakeSocialAppApi()
        repository = newProcess()
    }

    @Test
    fun `getItems returns items from api`() = runTest {
        fakeApi.itemsResponse = listOf(sampleDto(1), sampleDto(2))

        val result = repository.getItems()

        assertTrue(result is NetworkResult.Success)
        assertEquals(2, (result as NetworkResult.Success).data.size)
    }

    @Test
    fun `getItems caches after first call`() = runTest {
        fakeApi.itemsResponse = listOf(sampleDto(1))
        repository.getItems()

        fakeApi.itemsResponse = listOf(sampleDto(1), sampleDto(2), sampleDto(3))
        val result = repository.getItems()

        // Should return cached (1 item), not refreshed (3 items)
        assertEquals(1, (result as NetworkResult.Success).data.size)
    }

    @Test
    fun `getItems forceRefresh bypasses cache`() = runTest {
        fakeApi.itemsResponse = listOf(sampleDto(1))
        repository.getItems()

        fakeApi.itemsResponse = listOf(sampleDto(1), sampleDto(2))
        val result = repository.getItems(forceRefresh = true)

        assertEquals(2, (result as NetworkResult.Success).data.size)
    }

    @Test
    fun `getItems returns NETWORK error on IOException`() = runTest {
        fakeApi.shouldThrow = IOException("No connection")

        val result = repository.getItems()

        assertTrue(result is NetworkResult.Error)
        assertEquals(ErrorType.NETWORK, (result as NetworkResult.Error).type)
    }

    @Test
    fun `getItems returns UNKNOWN error for generic exceptions`() = runTest {
        fakeApi.shouldThrow = RuntimeException("some internal error")

        val result = repository.getItems()

        assertTrue(result is NetworkResult.Error)
        assertEquals(ErrorType.UNKNOWN, (result as NetworkResult.Error).type)
    }

    @Test(expected = CancellationException::class)
    fun `getItems rethrows CancellationException`() = runTest {
        fakeApi.shouldThrow = CancellationException("cancelled")
        repository.getItems()
    }

    @Test
    fun `getItem returns from cache when available`() = runTest {
        fakeApi.itemsResponse = listOf(sampleDto(1), sampleDto(2))
        repository.getItems() // populate cache

        fakeApi.shouldThrow = IOException("should not be called")
        val result = repository.getItem(1)

        assertTrue(result is NetworkResult.Success)
        assertEquals(1, (result as NetworkResult.Success).data.id)
    }

    @Test
    fun `getItem falls back to api when not in cache`() = runTest {
        fakeApi.singleItemResponse = sampleDto(5)

        val result = repository.getItem(5)

        assertTrue(result is NetworkResult.Success)
        assertEquals(5, (result as NetworkResult.Success).data.id)
    }

    @Test
    fun `getItem returns error when api fails and not cached`() = runTest {
        fakeApi.shouldThrow = IOException("timeout")

        val result = repository.getItem(1)

        assertTrue(result is NetworkResult.Error)
    }

    @Test(expected = CancellationException::class)
    fun `getItem rethrows CancellationException`() = runTest {
        fakeApi.shouldThrow = CancellationException("cancelled")
        repository.getItem(1)
    }

    @Test
    fun `a read retries once after a connection failure`() = runTest {
        fakeApi.failures += IOException("connection reset")
        fakeApi.itemsResponse = listOf(sampleDto(1))

        val result = repository.getItems()

        assertTrue(result is NetworkResult.Success)
        assertEquals(2, fakeApi.calls)
    }

    @Test
    fun `a read gives up after the second failure`() = runTest {
        fakeApi.shouldThrow = IOException("No connection")

        val result = repository.getItem(1)

        assertEquals(ErrorType.NETWORK, (result as NetworkResult.Error).type)
        assertEquals(2, fakeApi.calls)
    }

    @Test
    fun `a read retries a gateway error`() = runTest {
        fakeApi.failures += httpError(503)
        fakeApi.singleItemResponse = sampleDto(5)

        val result = repository.getItem(5)

        assertTrue(result is NetworkResult.Success)
        assertEquals(2, fakeApi.calls)
    }

    @Test
    fun `a read does not retry a timeout or a client error`() = runTest {
        for (error in listOf(SocketTimeoutException("slow"), httpError(404))) {
            fakeApi.calls = 0
            fakeApi.shouldThrow = error

            repository.getItem(1)

            assertEquals(error.toString(), 1, fakeApi.calls)
        }
    }

    @Test
    fun `a new process serves the saved list when the network is gone`() = runTest {
        fakeApi.itemsResponse = listOf(sampleDto(1), sampleDto(2))
        repository.getItems()

        fakeApi.shouldThrow = IOException("airplane mode")
        val result = newProcess().getItems() as NetworkResult.Success

        assertEquals(listOf(1, 2), result.data.map { it.id })
        assertTrue(result.offline)
    }

    @Test
    fun `saved data does not stop the next call from trying the network`() = runTest {
        fakeApi.itemsResponse = listOf(sampleDto(1))
        repository.getItems()
        val restarted = newProcess()
        fakeApi.shouldThrow = IOException("airplane mode")
        restarted.getItems()

        fakeApi.shouldThrow = null
        fakeApi.itemsResponse = listOf(sampleDto(1), sampleDto(2))
        val result = restarted.getItems() as NetworkResult.Success

        assertEquals(2, result.data.size)
        assertFalse(result.offline)
    }

    @Test
    fun `a server error serves the saved list and a client error does not`() = runTest {
        fakeApi.itemsResponse = listOf(sampleDto(1))
        repository.getItems()

        fakeApi.shouldThrow = httpError(500)
        assertTrue(newProcess().getItems() is NetworkResult.Success)

        fakeApi.shouldThrow = httpError(404)
        assertTrue(newProcess().getItems() is NetworkResult.Error)
        assertTrue(newProcess().getItem(1) is NetworkResult.Error)
    }

    @Test
    fun `an item opens offline from the saved list`() = runTest {
        fakeApi.itemsResponse = listOf(sampleDto(1), sampleDto(2))
        repository.getItems()

        fakeApi.shouldThrow = IOException("airplane mode")
        val result = newProcess().getItem(2) as NetworkResult.Success

        assertEquals("Item 2", result.data.title)
        assertTrue(result.offline)
    }

    @Test
    fun `a damaged cache file reports the network error`() = runTest {
        folder.root.resolve("items.json").writeText("{not json")
        fakeApi.shouldThrow = IOException("airplane mode")

        val result = repository.getItems()

        assertEquals(ErrorType.NETWORK, (result as NetworkResult.Error).type)
    }

    private fun newProcess() = ItemRepositoryImpl(fakeApi, ItemDiskCache(folder.root))

    private fun httpError(code: Int) =
        HttpException(Response.error<ItemDto>(code, "".toResponseBody()))

    private fun sampleDto(id: Int) = ItemDto(
        id = id,
        title = "Item $id",
        description = "Description $id",
        price = 100.0 * id,
        imageUrl = "",
        location = "New York",
    )
}

private class FakeSocialAppApi : SocialAppApi {
    var itemsResponse: List<ItemDto> = emptyList()
    var singleItemResponse: ItemDto? = null
    var shouldThrow: Exception? = null
    val failures = ArrayDeque<Exception>()
    var calls = 0

    private fun attempt() {
        calls++
        failures.removeFirstOrNull()?.let { throw it }
        shouldThrow?.let { throw it }
    }

    override suspend fun getItems(): List<ItemDto> {
        attempt()
        return itemsResponse
    }

    override suspend fun getItem(id: Int): ItemDto {
        attempt()
        return singleItemResponse ?: itemsResponse.first { it.id == id }
    }
}
