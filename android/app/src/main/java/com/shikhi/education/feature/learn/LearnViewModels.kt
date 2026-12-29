package com.shikhi.education.feature.learn

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.shikhi.education.core.bank.QuestionBank
import com.shikhi.education.core.data.CurriculumRepository
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.Chapter
import com.shikhi.education.core.model.StudentGroup
import com.shikhi.education.core.model.Subject
import com.shikhi.education.ui.navigation.ChaptersRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shared refresh status for offline-first lists. */
data class RefreshStatus(val refreshing: Boolean = false, val failed: Boolean = false, val loadedOnce: Boolean = false)

data class ListUiState<T>(
    val items: List<T> = emptyList(),
    val status: RefreshStatus = RefreshStatus(),
    val language: AppLanguage = AppLanguage.BN,
) {
    val showOfflineBanner get() = status.failed && items.isNotEmpty()
    val showError get() = status.failed && items.isEmpty()
    val showEmpty get() = !status.failed && !status.refreshing && status.loadedOnce && items.isEmpty()
    val showLoading get() = items.isEmpty() && (status.refreshing || !status.loadedOnce) && !status.failed
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubjectListViewModel @Inject constructor(
    private val bank: QuestionBank,
    private val repository: CurriculumRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val key = MutableStateFlow<Pair<Int, StudentGroup?>?>(null)
    private val status = MutableStateFlow(RefreshStatus())

    val state: StateFlow<ListUiState<Subject>> = combine(
        key.filterNotNull().flatMapLatest { (level, group) -> repository.observeSubjects(level, group) },
        status,
    ) { items, st ->
        // Subjects that already have questions come first; the curriculum order is kept otherwise.
        ListUiState(items.sortedBy { if (bank.questionCount(it.id) > 0) 0 else 1 }, st, settings.currentLanguage())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListUiState())

    fun questionCount(subjectId: String): Int = bank.questionCount(subjectId)

    fun load(classLevel: Int, group: StudentGroup?) {
        val newKey = classLevel to group
        if (key.value == newKey && status.value.loadedOnce) return
        key.value = newKey
        refresh()
    }

    fun refresh() {
        val level = key.value?.first ?: return
        status.update { it.copy(refreshing = true, failed = false) }
        viewModelScope.launch {
            val result = repository.refreshSubjects(level)
            status.value = RefreshStatus(refreshing = false, failed = result.isFailure, loadedOnce = true)
        }
    }
}

@HiltViewModel
class ChapterListViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: CurriculumRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val subjectId: String = savedStateHandle.toRoute<ChaptersRoute>().subjectId
    private val status = MutableStateFlow(RefreshStatus())

    val state: StateFlow<ListUiState<Chapter>> = combine(repository.observeChapters(subjectId), status) { items, st ->
        ListUiState(items, st, settings.currentLanguage())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListUiState())

    init { refresh() }

    fun refresh() {
        status.update { it.copy(refreshing = true, failed = false) }
        viewModelScope.launch {
            val result = repository.refreshChapters(subjectId)
            status.value = RefreshStatus(refreshing = false, failed = result.isFailure, loadedOnce = true)
        }
    }
}
