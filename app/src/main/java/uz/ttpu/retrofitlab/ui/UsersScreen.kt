package uz.ttpu.retrofitlab.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import uz.ttpu.retrofitlab.data.User

/** Item 5: the screen never touches Retrofit. It reads StateFlows and forwards clicks. */
@Composable
fun UsersScreen(modifier: Modifier = Modifier, vm: UsersViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val details by vm.details.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.load() }
    // Coming back from Wi-Fi settings (item 10): try again once.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onReturnFromSettings() }

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("GitHub users (per_page = 5)", style = MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick = vm::loadMissingUser, modifier = Modifier.padding(vertical = 8.dp)) {
            Text("Debug: load ${UsersViewModel.MISSING_LOGIN}")
        }
        details[UsersViewModel.MISSING_LOGIN]?.let { DetailLine(it) }
        HorizontalDivider()

        when (val s = state) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.testTag("loading"))
            }
            is UiState.Error -> ErrorBlock(s, onRetry = vm::retry)
            is UiState.Success -> LazyColumn(Modifier.testTag("userList")) {
                items(s.users, key = { it.id }) { user ->
                    UserRow(user, details[user.login], onClick = { vm.toggleDetail(user.login) })
                }
            }
        }
    }
}

@Composable
private fun UserRow(user: User, detail: DetailState?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    ) {
        Text(user.login, style = MaterialTheme.typography.titleMedium)
        detail?.let { DetailLine(it) }
    }
    HorizontalDivider()
}

@Composable
private fun DetailLine(detail: DetailState) {
    when (detail) {
        DetailState.Loading -> Text("loading…", style = MaterialTheme.typography.bodySmall)
        is DetailState.Failed -> Text(detail.message, color = MaterialTheme.colorScheme.error)
        is DetailState.Loaded -> Column {
            Text("id = ${detail.user.id}", style = MaterialTheme.typography.bodySmall)
            Text("avatarUrl = ${detail.user.avatarUrl}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ErrorBlock(state: UiState.Error, onRetry: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(state.message, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        Text("Failed retries: ${state.failedRetries} / ${UsersViewModel.MAX_RETRIES}")
        if (state.canRetry) {
            Button(onClick = onRetry) { Text("Retry") }
        } else {
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }) {
                Text("Open Wi-Fi settings")
            }
        }
    }
}
