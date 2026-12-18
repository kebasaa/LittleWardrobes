package io.github.kebasaa.littlewardrobes.ui.common.media

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MediaImportState(
    val isImporting: Boolean = false,
    /** Stored, but not yet handed over to the screen. */
    val added: List<MediaAssetEntity> = emptyList(),
    /** How many of the last files could not be read. */
    val failed: Int = 0,
)

/** Imports for one `MediaPickerButton`, so that turning the phone does not interrupt a long video. */
class MediaImportViewModel(private val store: MediaStore) : ViewModel() {
    private val _state = MutableStateFlow(MediaImportState())
    val state: StateFlow<MediaImportState> = _state.asStateFlow()

    fun importFrom(uris: List<Uri>) = importEach(uris) { store.importFrom(it) }

    fun importCapture(capture: String) = importEach(listOf(capture)) { store.importCapture(it) }

    /** The screen has received [MediaImportState.added]. */
    fun onHandedOver() = _state.update { it.copy(added = emptyList()) }

    private fun <T> importEach(sources: List<T>, importOne: suspend (T) -> MediaAssetEntity) {
        if (sources.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isImporting = true, failed = 0) }
            val added = mutableListOf<MediaAssetEntity>()
            var failed = 0
            for (source in sources) {
                try {
                    added += importOne(source)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Unreadable, no space left, ...: the others are still added.
                    failed++
                }
            }
            _state.update {
                // The same photo chosen twice is one asset.
                it.copy(
                    isImporting = false,
                    added = (it.added + added).distinctBy { asset -> asset.id },
                    failed = failed,
                )
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                MediaImportViewModel(app.container.mediaStore)
            }
        }
    }
}
