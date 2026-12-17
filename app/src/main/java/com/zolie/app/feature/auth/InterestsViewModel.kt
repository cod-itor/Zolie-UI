package com.zolie.app.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.InterestDto
import kotlinx.coroutines.launch

class InterestsViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {
    var interests by mutableStateOf<List<InterestDto>>(emptyList())
        private set
    var isLoading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<AppError?>(null)
        private set
    var isSaving by mutableStateOf(false)
        private set
    var saveError by mutableStateOf<AppError?>(null)
        private set
    var saved by mutableStateOf(false)
        private set

    init {
        load()
    }

    fun load() {
        isLoading = true
        loadError = null
        viewModelScope.launch {
            when (val result = authRepository.listAllInterests()) {
                is ApiResult.Success -> interests = result.data
                is ApiResult.Failure -> loadError = result.error
            }
            isLoading = false
        }
    }

    fun clearSaveError() {
        saveError = null
    }

    fun save(selectedIds: List<Int>) {
        if (isSaving || selectedIds.size < 3) return
        isSaving = true
        saveError = null
        viewModelScope.launch {
            when (val result = authRepository.saveMyInterests(selectedIds)) {
                is ApiResult.Success -> saved = true
                is ApiResult.Failure -> saveError = result.error
            }
            isSaving = false
        }
    }
}
