package com.pzverkov.socialapp.feature.itemdetail.presentation

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pzverkov.socialapp.core.ai.AiAvailability
import com.pzverkov.socialapp.core.ai.AiFeature
import com.pzverkov.socialapp.core.ai.AiResult
import com.pzverkov.socialapp.core.ai.OnDeviceAiClient
import com.pzverkov.socialapp.core.ai.OnDeviceTranslator
import com.pzverkov.socialapp.core.domain.NetworkResult
import java.util.Locale
import com.pzverkov.socialapp.core.sharing.ShareLinkBuilder
import com.pzverkov.socialapp.core.store.Store
import com.pzverkov.socialapp.core.store.StoreInterceptor
import com.pzverkov.socialapp.core.domain.FavoriteRepository
import com.pzverkov.socialapp.core.model.Item
import com.pzverkov.socialapp.core.domain.ItemRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@AssistedInject
class ItemDetailViewModel(
    @Assisted private val itemId: Int,
    private val itemRepository: ItemRepository,
    private val favoriteRepository: FavoriteRepository,
    private val shareLinkBuilder: ShareLinkBuilder,
    private val aiClient: OnDeviceAiClient,
    private val translator: OnDeviceTranslator,
    storeInterceptors: Set<@JvmSuppressWildcards StoreInterceptor> = emptySet(),
) : ViewModel() {

    private val store = Store<ItemDetailState, ItemDetailEvent>(
        initialState = ItemDetailState.Loading,
        interceptors = storeInterceptors.toList(),
    )

    val state: StateFlow<ItemDetailState> = store.state
    val events: SharedFlow<ItemDetailEvent> = store.events

    private var loadedItem: Item? = null
    private var sourceLanguageTag: String? = null

    init {
        loadItem()
        observeFavorite()
    }

    fun retry() {
        store.updateState { ItemDetailState.Loading }
        loadItem()
    }

    private fun loadItem() {
        viewModelScope.launch {
            when (val result = itemRepository.getItem(itemId)) {
                is NetworkResult.Success -> {
                    loadedItem = result.data
                    val isFavorite = favoriteRepository.isFavorite(itemId)
                    store.updateState {
                        ItemDetailState.Loaded(result.data.toDetailUiModel(isFavorite), offline = result.offline)
                    }
                    resolveAiCapabilities()
                }
                is NetworkResult.Error -> {
                    store.updateState { ItemDetailState.Error(result.type) }
                }
            }
        }
    }

    private fun resolveAiCapabilities() {
        viewModelScope.launch {
            val canSummarize = aiClient.availability(AiFeature.SUMMARIZATION) != AiAvailability.UNAVAILABLE
            val canDescribe = aiClient.availability(AiFeature.IMAGE_DESCRIPTION) == AiAvailability.AVAILABLE
            updateLoaded {
                it.copy(
                    summary = if (canSummarize) SummaryUiState.Available else SummaryUiState.Hidden,
                    canDescribeImage = canDescribe,
                )
            }
            resolveTranslation()
        }
    }

    /** Offer translation only when the description is in a language other than the device's. */
    private suspend fun resolveTranslation() {
        val item = loadedItem ?: return
        val detected = translator.detectLanguage(item.description) ?: return
        if (detected != Locale.getDefault().language) {
            sourceLanguageTag = detected
            updateLoaded { it.copy(translation = TranslationUiState.Available(detected)) }
        }
    }

    private fun observeFavorite() {
        viewModelScope.launch {
            favoriteRepository.observeFavoriteIds().collect { favoriteIds ->
                val item = loadedItem ?: return@collect
                updateLoaded { it.copy(item = item.toDetailUiModel(item.id in favoriteIds)) }
            }
        }
    }

    /** AI summary requested by the user; only valid once the item is loaded. */
    fun onSummarizeClicked() {
        val item = (state.value as? ItemDetailState.Loaded)?.item ?: return
        updateLoaded { it.copy(summary = SummaryUiState.Loading) }
        viewModelScope.launch {
            val summary = when (val result = aiClient.summarize(item.description)) {
                is AiResult.Success -> SummaryUiState.Ready(result.value)
                else -> SummaryUiState.Failed
            }
            updateLoaded { it.copy(summary = summary) }
        }
    }

    fun onTranslateClicked() {
        val loaded = state.value as? ItemDetailState.Loaded ?: return
        val source = sourceLanguageTag ?: return
        val text = loaded.item.description
        updateLoaded { it.copy(translation = TranslationUiState.Loading) }
        viewModelScope.launch {
            val next = when (val result = translator.translate(text, source, Locale.getDefault().language)) {
                is AiResult.Success -> TranslationUiState.Translated(result.value)
                else -> TranslationUiState.Failed
            }
            updateLoaded { it.copy(translation = next) }
        }
    }

    fun onShowOriginalClicked() {
        val source = sourceLanguageTag ?: return
        updateLoaded { it.copy(translation = TranslationUiState.Available(source)) }
    }

    /** Image bitmap supplied by the screen for on-device alt-text generation (a11y path). */
    fun onImageLoaded(bitmap: Bitmap) {
        viewModelScope.launch {
            val result = aiClient.describeImage(bitmap)
            if (result is AiResult.Success) {
                updateLoaded { it.copy(imageContentDescription = result.value) }
            }
        }
    }

    private fun updateLoaded(transform: (ItemDetailState.Loaded) -> ItemDetailState.Loaded) {
        store.updateState { current ->
            if (current is ItemDetailState.Loaded) transform(current) else current
        }
    }

    fun onFavoriteClicked() {
        viewModelScope.launch {
            favoriteRepository.toggleFavorite(itemId)
        }
    }

    fun onShareClicked() {
        val item = (state.value as? ItemDetailState.Loaded)?.item ?: return
        val text = shareLinkBuilder.buildShareText(item.title, item.formattedPrice, item.id)
        store.emitEvent(ItemDetailEvent.ShareItem(text))
    }

    fun onBuyClicked() {
        val item = (state.value as? ItemDetailState.Loaded)?.item ?: return
        store.emitEvent(ItemDetailEvent.ShowPurchaseMessage(item.title))
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey(Factory::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ManualViewModelAssistedFactory {
        fun create(@Assisted itemId: Int): ItemDetailViewModel
    }
}
