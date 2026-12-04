package uz.ttpu.retrofitlab.ui

import uz.ttpu.retrofitlab.data.User

/** Item 7. The screen draws exactly one of these. */
sealed interface UiState {
    data object Loading : UiState
    data class Success(val users: List<User>) : UiState
    /**
     * @param failedRetries n from item 10: how many times Retry was tapped and failed again.
     * @param canRetry false once n reaches [UsersViewModel.MAX_RETRIES]; the screen then offers Wi-Fi settings.
     */
    data class Error(val message: String, val failedRetries: Int = 0, val canRetry: Boolean = true) : UiState
}

/** Item 6. State of the "tap a login" detail call, kept separately so the list stays on screen. */
sealed interface DetailState {
    data object Loading : DetailState
    data class Loaded(val user: User) : DetailState
    data class Failed(val message: String) : DetailState
}
