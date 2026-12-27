package com.pzverkov.socialapp.feature.itemlist.data

import com.pzverkov.socialapp.core.model.ErrorType
import com.pzverkov.socialapp.core.domain.NetworkResult
import com.pzverkov.socialapp.core.model.Item
import com.pzverkov.socialapp.core.domain.ItemRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
@Inject
class ItemRepositoryImpl(
    private val api: SocialAppApi,
) : ItemRepository {

    private val cacheMutex = Mutex()
    private var cachedItems: List<Item>? = null

    override suspend fun getItems(forceRefresh: Boolean): NetworkResult<List<Item>> {
        if (!forceRefresh) {
            cacheMutex.withLock {
                cachedItems?.let { return NetworkResult.Success(it) }
            }
        }

        return safeApiCall {
            val items = api.getItems().map { it.toDomain() }
            cacheMutex.withLock { cachedItems = items }
            items
        }
    }

    override suspend fun getItem(id: Int): NetworkResult<Item> {
        cacheMutex.withLock {
            cachedItems?.find { it.id == id }?.let { return NetworkResult.Success(it) }
        }

        return safeApiCall {
            api.getItem(id).toDomain()
        }
    }

    private suspend fun <T> safeApiCall(block: suspend () -> T): NetworkResult<T> {
        return try {
            NetworkResult.Success(retryOnce(block))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            NetworkResult.Error(ErrorType.NETWORK)
        } catch (e: Exception) {
            NetworkResult.Error(ErrorType.UNKNOWN)
        }
    }

    // Reads only: a second attempt must be safe to repeat. Timeouts fail straight away so the
    // wait stays within the client's call timeout. The random delay spreads out reconnects.
    private suspend fun <T> retryOnce(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: Exception) {
            val transient = when (e) {
                is InterruptedIOException -> false
                is IOException -> true
                is HttpException -> e.code() in 502..504
                else -> false
            }
            if (!transient) throw e
            delay(Random.nextLong(500, 1_000))
            block()
        }
    }
}
