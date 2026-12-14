package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.MembersRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface MembersUiState {
    data object Unauthenticated : MembersUiState
    data object Loading : MembersUiState
    data class Success(val totalMembers: Long) : MembersUiState
    data class Error(val message: String) : MembersUiState
}

class MembersViewModel(
    private val membersRepository: MembersRepository,
    private val currentUserId: String
) : ViewModel() {

    private val syncErrorMessage = MutableStateFlow<String?>(null)

    private val observedMembersFlow = membersRepository.observeTotalMembers()
        .map<Long, MembersUiState> { total ->
            MembersUiState.Success(total)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing member count for $currentUserId", rootError)
            emit(
                MembersUiState.Error(
                    rootError.localizedMessage ?: "No se pudo consultar el contador de miembros"
                )
            )
        }

    val totalMembersState: StateFlow<MembersUiState> = combine(
        observedMembersFlow,
        syncErrorMessage
    ) { observedState, syncError ->
        when (observedState) {
            is MembersUiState.Success -> {
                if (observedState.totalMembers == 0L && syncError != null) {
                    MembersUiState.Error(syncError)
                } else {
                    observedState
                }
            }
            else -> observedState
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = MembersUiState.Loading
    )

    init {
        refreshMembership()
    }

    fun refreshMembership() {
        viewModelScope.launch {
            syncErrorMessage.value = null
            membersRepository.recordMemberEntry()
                .onFailure { error ->
                    syncErrorMessage.value =
                        error.localizedMessage ?: "Sin conexión para registrar tu ingreso"
                }
        }
    }

    private companion object {
        const val TAG = "MembersVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
