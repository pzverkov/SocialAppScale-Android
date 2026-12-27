package com.pzverkov.socialapp.feature.itemlist.data

import com.pzverkov.socialapp.core.network.ErrorType
import com.pzverkov.socialapp.core.network.NetworkResult
import com.pzverkov.socialapp.feature.itemlist.domain.model.Item
import com.pzverkov.socialapp.feature.itemlist.domain.repository.ItemRepository
import java.io.IOException
import java.io.InterruptedIOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

@Singleton
class ItemRepositoryImpl @Inject constructor(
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
