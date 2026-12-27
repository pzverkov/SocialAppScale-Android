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
    private val diskCache: ItemDiskCache,
) : ItemRepository {

    private val cacheMutex = Mutex()
    private var cachedItems: List<Item>? = null

    override suspend fun getItems(forceRefresh: Boolean): NetworkResult<List<Item>> {
        if (!forceRefresh) {
            cacheMutex.withLock {
                cachedItems?.let { return NetworkResult.Success(it) }
            }
        }

        return safeApiCall(saved = { diskCache.read()?.map { it.toDomain() } }) {
            val dtos = api.getItems()
            val items = dtos.map { it.toDomain() }
            cacheMutex.withLock {
                cachedItems = items
                diskCache.write(dtos)
            }
            items
        }
    }

    override suspend fun getItem(id: Int): NetworkResult<Item> {
        cacheMutex.withLock {
            cachedItems?.find { it.id == id }?.let { return NetworkResult.Success(it) }
        }

        return safeApiCall(saved = { diskCache.read()?.find { it.id == id }?.toDomain() }) {
            api.getItem(id).toDomain()
        }
    }

    // Saved data stays out of the memory cache, so the next call asks the network again.
    private suspend fun <T> safeApiCall(saved: suspend () -> T?, block: suspend () -> T): NetworkResult<T> {
        return try {
            NetworkResult.Success(retryOnce(block))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            saved().asOffline(ErrorType.NETWORK)
        } catch (e: HttpException) {
            // A 4xx is an answer, for example "this item is gone". Only a failing server gets the copy.
            if (e.code() >= 500) saved().asOffline(ErrorType.UNKNOWN) else NetworkResult.Error(ErrorType.UNKNOWN)
        } catch (e: Exception) {
            NetworkResult.Error(ErrorType.UNKNOWN)
        }
    }

    private fun <T> T?.asOffline(error: ErrorType): NetworkResult<T> =
        if (this == null) NetworkResult.Error(error) else NetworkResult.Success(this, offline = true)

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
