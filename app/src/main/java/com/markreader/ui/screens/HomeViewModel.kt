package com.markreader.ui.screens

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.markreader.data.ReadingPositionRepository
import com.markreader.data.RecentFile
import com.markreader.data.RecentFilesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val recentFilesRepository = RecentFilesRepository.getInstance(application)
    private val readingPositions = ReadingPositionRepository.getInstance(application)

    private val _launchPickerSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val launchPickerSignal: SharedFlow<Unit> = _launchPickerSignal.asSharedFlow()

    private val _launchCreateSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val launchCreateSignal: SharedFlow<Unit> = _launchCreateSignal.asSharedFlow()

    private val _navigateToViewer = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val navigateToViewer: SharedFlow<String> = _navigateToViewer.asSharedFlow()

    private val _navigateToEditor = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val navigateToEditor: SharedFlow<String> = _navigateToEditor.asSharedFlow()

    /** Null until the first DataStore emission, so the UI can avoid flashing the empty state. */
    val recentFiles: StateFlow<List<RecentFile>?> = recentFilesRepository.recentFiles
        .map<List<RecentFile>, List<RecentFile>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SHARING_STOP_TIMEOUT_MS), null)

    /** How far through each file the reader got, as a percent by URI; absent for none. */
    val readingProgress: StateFlow<Map<String, Int>> = readingPositions.positions
        .map { positions ->
            positions.mapNotNull { (uri, position) -> position.progressPercent?.let { uri to it } }.toMap()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SHARING_STOP_TIMEOUT_MS), emptyMap())

    fun onOpenFileRequested() {
        _launchPickerSignal.tryEmit(Unit)
    }

    fun onNewFileRequested() {
        _launchCreateSignal.tryEmit(Unit)
    }

    fun onFilePicked(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            _navigateToViewer.emit(uri.toString())
        }
    }

    fun onRecentFileClicked(uriString: String) {
        viewModelScope.launch {
            _navigateToViewer.emit(uriString)
        }
    }

    fun onRemoveRecentFile(uriString: String) {
        viewModelScope.launch {
            recentFilesRepository.remove(uriString)
        }
        // Gone from the list means gone: opened again, it starts at the top.
        readingPositions.remove(uriString)
    }

    fun onNewFileCreated(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val displayName = resolveDisplayName(uri)
            recentFilesRepository.recordOpen(uri.toString(), displayName)
            _navigateToEditor.emit(uri.toString())
        }
    }

    private suspend fun resolveDisplayName(uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val cursor = getApplication<Application>().contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            cursor?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (ex: CancellationException) {
            // Rethrown before the clauses below, and load-bearing: CancellationException is an
            // IllegalStateException, so catching that would swallow the coroutine's cancellation.
            throw ex
        } catch (_: SecurityException) {
            // Grant revoked since the document was last opened.
            null
        } catch (_: IllegalArgumentException) {
            // No provider behind the authority, or it does not offer the column.
            null
        } catch (_: IllegalStateException) {
            // The provider answered but is in no state to be queried.
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: ""
    }
}
