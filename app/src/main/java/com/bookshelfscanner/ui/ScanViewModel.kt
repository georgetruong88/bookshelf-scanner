package com.bookshelfscanner.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bookshelfscanner.data.Book
import com.bookshelfscanner.data.BookRepository
import com.bookshelfscanner.ocr.ShelfScanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data object Processing : ScanUiState
    data class Done(val results: List<Book>) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val shelfScanner: ShelfScanner,
    private val repository: BookRepository
) : ViewModel() {

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    val library: StateFlow<List<Book>> = repository.observeLibrary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedBook = MutableStateFlow<Book?>(null)
    val selectedBook: StateFlow<Book?> = _selectedBook.asStateFlow()

    fun selectBook(book: Book) {
        _selectedBook.value = book
    }

    fun onPhotoCaptured(bitmap: Bitmap) {
        _scanState.value = ScanUiState.Processing
        viewModelScope.launch {
            try {
                val spineTexts = withContext(Dispatchers.Default) { shelfScanner.scan(bitmap) }
                if (spineTexts.isEmpty()) {
                    _scanState.value = ScanUiState.Error(
                        "No spine text detected. Try a closer, well-lit photo of a single shelf row."
                    )
                    return@launch
                }
                val books = repository.lookup(spineTexts)
                repository.saveToLibrary(books)
                _scanState.value = ScanUiState.Done(books)
            } catch (e: Exception) {
                _scanState.value = ScanUiState.Error(e.message ?: "Scan failed")
            }
        }
    }

    fun resetScan() {
        _scanState.value = ScanUiState.Idle
    }

    fun deleteFromLibrary(id: Long) {
        viewModelScope.launch { repository.deleteFromLibrary(id) }
    }
}
