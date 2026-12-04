package uz.ttpu.retrofitlab

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import uz.ttpu.retrofitlab.data.GitHubService
import uz.ttpu.retrofitlab.data.User
import uz.ttpu.retrofitlab.ui.DetailState
import uz.ttpu.retrofitlab.ui.UiState
import uz.ttpu.retrofitlab.ui.UsersViewModel
import java.io.IOException

/** Items 5, 7 and 10 with a fake service: "airplane mode" is just a flag. */
@OptIn(ExperimentalCoroutinesApi::class)
class UsersViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private class FakeService : GitHubService {
        var offline = false
        var calls = 0
        val users = List(5) { User(it + 1L, "user$it", "https://a/$it") }
        override suspend fun users(perPage: Int): List<User> {
            calls++
            if (offline) throw IOException("Unable to resolve host \"api.github.com\"")
            return users.take(perPage)
        }
        override suspend fun user(login: String): User {
            if (offline) throw IOException("offline")
            return users.firstOrNull { it.login == login }
                ?: throw HttpException(Response.error<User>(404, "{}".toResponseBody()))
        }
    }

    private val fake = FakeService()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun load_goes_Loading_then_Success_with_5_users() = runTest(dispatcher) {
        val vm = UsersViewModel(fake)
        vm.load()
        assertEquals(UiState.Loading, vm.state.value)
        advanceUntilIdle()
        assertEquals(UiState.Success(fake.users), vm.state.value)
    }

    @Test fun load_twice_calls_the_api_once() = runTest(dispatcher) {
        val vm = UsersViewModel(fake)
        vm.load(); advanceUntilIdle()
        vm.load(); advanceUntilIdle()
        assertEquals(1, fake.calls)
    }

    @Test fun offline_shows_No_network_and_three_failed_retries_hide_Retry() = runTest(dispatcher) {
        fake.offline = true
        val vm = UsersViewModel(fake)
        vm.load(); advanceUntilIdle()
        assertEquals(UiState.Error("No network", failedRetries = 0, canRetry = true), vm.state.value)

        vm.retry(); advanceUntilIdle()
        vm.retry(); advanceUntilIdle()
        assertEquals(UiState.Error("No network", failedRetries = 2, canRetry = true), vm.state.value)

        vm.retry(); advanceUntilIdle()
        assertEquals(UiState.Error("No network", failedRetries = 3, canRetry = false), vm.state.value)
    }

    @Test fun successful_retry_loads_the_list_and_resets_n() = runTest(dispatcher) {
        fake.offline = true
        val vm = UsersViewModel(fake)
        vm.load(); advanceUntilIdle()
        vm.retry(); advanceUntilIdle()
        assertEquals(1, (vm.state.value as UiState.Error).failedRetries)

        fake.offline = false
        vm.retry(); advanceUntilIdle()
        assertEquals(UiState.Success(fake.users), vm.state.value)

        // n really is 0 again: the next failure starts from 0.
        fake.offline = true
        vm.retry(); advanceUntilIdle()
        assertEquals(1, (vm.state.value as UiState.Error).failedRetries)
    }

    @Test fun returning_from_settings_online_recovers_after_n_is_exhausted() = runTest(dispatcher) {
        fake.offline = true
        val vm = UsersViewModel(fake)
        vm.load(); advanceUntilIdle()
        repeat(3) { vm.retry(); advanceUntilIdle() }
        fake.offline = false
        vm.onReturnFromSettings(); advanceUntilIdle()
        assertEquals(UiState.Success(fake.users), vm.state.value)
    }

    @Test fun tapping_a_login_loads_its_detail_and_missing_login_gives_404() = runTest(dispatcher) {
        val vm = UsersViewModel(fake)
        vm.toggleDetail("user2"); advanceUntilIdle()
        assertEquals(DetailState.Loaded(fake.users[2]), vm.details.value["user2"])

        vm.loadMissingUser(); advanceUntilIdle()
        assertEquals(DetailState.Failed("Server error: 404"), vm.details.value[UsersViewModel.MISSING_LOGIN])

        vm.toggleDetail("user2")
        assertEquals(null, vm.details.value["user2"])
    }
}
