package com.wzyplay.store.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.wzyplay.store.data.AppEntry
import com.wzyplay.store.data.CatalogRepository
import com.wzyplay.store.data.InstalledAppInfo
import com.wzyplay.store.data.ResolvedApk
import com.wzyplay.store.data.StoreConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Immutable state for catalog, installed applications and GitHub discovery. */
data class CatalogUiState(
    val apps: List<AppEntry> = emptyList(),
    val config: StoreConfig = StoreConfig(),
    val storeUpdate: ResolvedApk? = null,
    val installed: Map<String, InstalledAppInfo> = emptyMap(),
    val latestVersions: Map<String, String> = emptyMap(),
    val loading: Boolean = true,
    val expandingIndex: Boolean = false,
    val indexError: String? = null,
    val discoverApps: List<AppEntry> = emptyList(),
    val discoverLoading: Boolean = false,
    val discoverError: String? = null,
)

/**
 * Owns catalog/discovery orchestration outside the Compose root.
 * UI state is immutable and updated atomically to avoid partial screen updates.
 */
class CatalogViewModel(
    private val repository: CatalogRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CatalogUiState())
    val uiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var discoveryJob: Job? = null
    private var versionsJob: Job? = null

    fun refresh(force: Boolean, currentVersionCode: Int, currentVersionName: String) {
        refreshJob?.cancel()
        versionsJob?.cancel()
        refreshJob = viewModelScope.launch {
            val hasCachedApps = _uiState.value.apps.isNotEmpty()
            _uiState.update {
                if (hasCachedApps) {
                    it.copy(expandingIndex = true, indexError = null)
                } else {
                    it.copy(loading = true, indexError = null)
                }
            }
            try {
                val config = repository.loadConfig()
                val update = repository.checkSelfUpdate(config, currentVersionCode, currentVersionName)
                val result = repository.loadCatalog(forceRefresh = force)
                result.fold(
                    onSuccess = { catalog ->
                        val installed = withContext(Dispatchers.IO) {
                            repository.getInstalledAppsMap(catalog.map { it.packageName })
                        }
                        _uiState.update {
                            it.copy(
                                apps = catalog,
                                config = config,
                                storeUpdate = update,
                                installed = installed,
                                loading = false,
                                expandingIndex = false,
                            )
                        }
                        resolveInstalledVersions(catalog, installed)
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                config = config,
                                storeUpdate = update,
                                indexError = error.message ?: "Erro ao carregar catálogo.",
                            )
                        }
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(indexError = error.message ?: "Erro ao carregar catálogo.")
                }
            } finally {
                if (currentCoroutineContext().isActive) {
                    _uiState.update { it.copy(loading = false, expandingIndex = false) }
                }
            }
        }
    }

    fun refreshInstalledApps(packageNames: Collection<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            val installed = repository.getInstalledAppsMap(packageNames)
            _uiState.update { it.copy(installed = installed) }
        }
    }

    fun searchDiscovery(query: String, category: String) {
        discoveryJob?.cancel()
        discoveryJob = viewModelScope.launch {
            _uiState.update { it.copy(discoverLoading = true, discoverError = null) }
            try {
                repository.discoverGithubApps(query, category)
                    .onSuccess { apps ->
                        _uiState.update { it.copy(discoverApps = apps) }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(discoverError = error.message ?: "Erro ao buscar no GitHub.")
                        }
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(discoverError = error.message ?: "Erro ao buscar no GitHub.")
                }
            } finally {
                if (currentCoroutineContext().isActive) {
                    _uiState.update { it.copy(discoverLoading = false) }
                }
            }
        }
    }

    private fun resolveInstalledVersions(
        catalog: List<AppEntry>,
        installed: Map<String, InstalledAppInfo>,
    ) {
        versionsJob?.cancel()
        versionsJob = viewModelScope.launch {
            val matched = catalog.filter { installed.containsKey(it.packageName) }
            for (app in matched) {
                val result = repository.resolveLatestApk(app)
                result.onSuccess { release ->
                    if (release.versionName.isNotBlank()) {
                        val key = app.id.ifBlank { app.packageName }
                        _uiState.update { state ->
                            if (state.latestVersions[key] == release.versionName) {
                                state
                            } else {
                                state.copy(latestVersions = state.latestVersions + (key to release.versionName))
                            }
                        }
                    }
                }
            }
        }
    }
}

class CatalogViewModelFactory(
    private val repository: CatalogRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(CatalogViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
        return CatalogViewModel(repository) as T
    }
}
