package com.pzverkov.socialapp.feature.itemlist.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.pzverkov.socialapp.core.domain.NetworkResult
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
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
@AssistedInject
class ItemListViewModel(
    private val itemRepository: ItemRepository,
    private val favoriteRepository: FavoriteRepository,
    private val shareLinkBuilder: ShareLinkBuilder,
    storeInterceptors: Set<@JvmSuppressWildcards StoreInterceptor> = emptySet(),
    @Assisted private val savedState: SavedStateHandle,
) : ViewModel() {

    private val store = Store<ItemListState, ItemListEvent>(
        initialState = ItemListState.Loading,
        interceptors = storeInterceptors.toList(),
    )

    val state: StateFlow<ItemListState> = store.state
    val events: SharedFlow<ItemListEvent> = store.events

    private val loadedItems = MutableStateFlow<List<Item>>(emptyList())
    // Kept apart from the screen state, so the notice also shows over the empty and search states.
    private val _offline = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = _offline.asStateFlow()
    // Saved state, so the screen comes back as the user left it after the system kills the process.
    val searchQuery: StateFlow<String> = savedState.getStateFlow(QUERY, "")
    val gridColumns: StateFlow<Int> = savedState.getStateFlow(COLUMNS, 2)
    val activeFilter: StateFlow<ItemFilter> = savedState.getStateFlow(FILTER, ItemFilter.ALL)

    init {
        loadItems()
        observeItemsWithFavoritesAndSearch()
    }

    fun loadItems() {
        store.updateState { ItemListState.Loading }
        viewModelScope.launch {
            when (val result = itemRepository.getItems()) {
                is NetworkResult.Success -> show(result)
                is NetworkResult.Error -> {
                    store.updateState { ItemListState.Error(result.type) }
                }
            }
        }
    }

    /** Asks the backend again without leaving the list: a failure keeps what is on screen. */
    fun refresh() {
        viewModelScope.launch {
            val result = itemRepository.getItems(forceRefresh = true)
            if (result is NetworkResult.Success) show(result)
        }
    }

    private fun show(result: NetworkResult.Success<List<Item>>) {
        _offline.value = result.offline
        loadedItems.value = result.data
        if (result.data.isEmpty()) {
            store.updateState { ItemListState.Empty }
        }
    }

    private fun observeItemsWithFavoritesAndSearch() {
        viewModelScope.launch {
            combine(
                loadedItems,
                favoriteRepository.observeFavoriteIds(),
                // Debounce only typed input; the initial empty query and clears pass through at
                // once so the list renders immediately instead of flashing Loading for 300ms.
                searchQuery.debounce { query -> if (query.isEmpty()) 0L else 300L },
                activeFilter,
            ) { items, favoriteIds, query, filter ->
                ItemsCombined(items, favoriteIds, query, filter)
            }.collect { (items, favoriteIds, query, filter) ->
                if (items.isEmpty()) return@collect

                var filtered = if (query.isBlank()) items else {
                    val lowerQuery = query.lowercase()
                    items.filter { item ->
                        item.title.lowercase().contains(lowerQuery) ||
                            item.description.lowercase().contains(lowerQuery) ||
                            item.location.lowercase().contains(lowerQuery)
                    }
                }

                if (filter == ItemFilter.FAVORITES) {
                    filtered = filtered.filter { it.id in favoriteIds }
                }

                val uiModels = filtered.map { it.toUiModel(isFavorite = it.id in favoriteIds) }

                store.updateState {
                    when {
                        filtered.isEmpty() && query.isNotBlank() -> ItemListState.SearchEmpty(query)
                        filtered.isEmpty() && filter == ItemFilter.FAVORITES -> ItemListState.Empty
                        else -> ItemListState.Loaded(uiModels, query)
                    }
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        savedState[QUERY] = query
    }

    fun onFilterChanged(filter: ItemFilter) {
        savedState[FILTER] = filter
    }

    fun toggleGridColumns() {
        savedState[COLUMNS] = if (gridColumns.value == 2) 1 else 2
    }

    fun onItemClicked(itemId: Int) {
        store.emitEvent(ItemListEvent.NavigateToDetail(itemId))
    }

    fun onShareClicked(item: ItemUiModel) {
        val text = shareLinkBuilder.buildShareText(item.title, item.formattedPrice, item.id)
        store.emitEvent(ItemListEvent.ShareItem(text))
    }

    fun onFavoriteClicked(itemId: Int) {
        viewModelScope.launch {
            favoriteRepository.toggleFavorite(itemId)
        }
    }

    @AssistedFactory
    @ViewModelAssistedFactoryKey(ItemListViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): ItemListViewModel = create(extras.createSavedStateHandle())

        fun create(@Assisted savedState: SavedStateHandle): ItemListViewModel
    }

    private companion object {
        const val QUERY = "query"
        const val COLUMNS = "columns"
        const val FILTER = "filter"
    }
}

private data class ItemsCombined(
    val items: List<Item>,
    val favoriteIds: Set<Int>,
    val query: String,
    val filter: ItemFilter,
)
