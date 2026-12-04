package uz.ttpu.retrofitlab.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.ttpu.retrofitlab.data.ApiInstance
import uz.ttpu.retrofitlab.data.ApiResult
import uz.ttpu.retrofitlab.data.GitHubService
import uz.ttpu.retrofitlab.data.safeApiCall

/**
 * Item 5. All API calls live here; the screen only reads [state] and [details] and calls these functions.
 * The default argument makes a no-arg constructor, so `viewModel()` can create it; tests pass a fake.
 */
class UsersViewModel(
    private val service: GitHubService = ApiInstance.createService(GitHubService::class.java),
) : ViewModel() {

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** login → detail call state (item 6 and the 404 debug button). */
    private val _details = MutableStateFlow<Map<String, DetailState>>(emptyMap())
    val details: StateFlow<Map<String, DetailState>> = _details.asStateFlow()

    /** n from item 10. */
    private var failedRetries = 0
    private var loadedOnce = false

    /** Called from LaunchedEffect. Does nothing if the list is already there (e.g. after rotation). */
    fun load() {
        if (loadedOnce) return
        fetchUsers(isRetry = false)
    }

    fun retry() = fetchUsers(isRetry = true)

    /** After the user comes back from Wi-Fi settings we try once more; success resets n. */
    fun onReturnFromSettings() {
        if (_state.value is UiState.Error) fetchUsers(isRetry = false)
    }

    private fun fetchUsers(isRetry: Boolean) {
        _state.value = UiState.Loading
        viewModelScope.launch {
            _state.value = when (val result = safeApiCall { service.users(GitHubService.PER_PAGE) }) {
                is ApiResult.Success -> {
                    failedRetries = 0
                    loadedOnce = true
                    Log.d(TAG, "loaded ${result.data.size} users, n reset to 0")
                    UiState.Success(result.data)
                }
                else -> {
                    if (isRetry) failedRetries++
                    Log.d(TAG, "load failed: $result, n=$failedRetries")
                    UiState.Error(
                        message = result.toMessage(),
                        failedRetries = failedRetries,
                        canRetry = failedRetries < MAX_RETRIES,
                    )
                }
            }
        }
    }

    /** Item 6: tap a login → GET /users/{login}. Tapping again hides it. */
    fun toggleDetail(login: String) {
        if (_details.value.containsKey(login)) {
            _details.update { it - login }
            return
        }
        loadDetail(login)
    }

    /** Item 10 debug button: a login that does not exist → 404. */
    fun loadMissingUser() = loadDetail(MISSING_LOGIN)

    private fun loadDetail(login: String) {
        _details.update { it + (login to DetailState.Loading) }
        viewModelScope.launch {
            val detail = when (val result = safeApiCall { service.user(login) }) {
                is ApiResult.Success -> DetailState.Loaded(result.data)
                else -> DetailState.Failed(result.toMessage())
            }
            _details.update { it + (login to detail) }
        }
    }

    companion object {
        const val TAG = "UsersViewModel"
        const val MAX_RETRIES = 3
        const val MISSING_LOGIN = "no-such-login-xyz"
    }
}

/** The texts the sheet asks for. */
fun ApiResult<*>.toMessage(): String = when (this) {
    is ApiResult.Success -> ""
    is ApiResult.NetworkError -> "No network"
    is ApiResult.HttpError -> "Server error: $code"
    is ApiResult.UnknownError -> "Unexpected error: ${cause::class.simpleName}"
}
