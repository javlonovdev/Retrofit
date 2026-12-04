# RetrofitLab — Seminar 13, Retrofit

One screen that loads GitHub users with Retrofit. Package `uz.ttpu.retrofitlab`, Kotlin, Jetpack Compose,
min SDK 24, target SDK 37. Retrofit 2.9.0, converter-gson 2.9.0, OkHttp logging-interceptor 4.10.0.

- **Branches:** `main` uses Gson. `moshi` is the optional part of item 10: Moshi instead of Gson, with `GitHubService` unchanged.
- **Tested on:** the `Medium_Phone_API_37.0` emulator against the real `api.github.com` (always `per_page=5`).
- **Tests:** `./gradlew testDebugUnitTest` → 15 JVM tests (MockWebServer + a fake service), all passing on both branches.

## Demo

<details>
<summary><b>Demo video (click to expand)</b></summary>

<!-- Put your recording here: edit this file on github.com and drag the .mp4 (max 40 s) onto this line.
     GitHub uploads it and inserts a link that plays inline. -->
*Video goes here: record it on your phone or emulator by following the scenario below.*

**Scenario, step by step (about 35 s):**

1. **Happy path.** Wi-Fi on, open the app → spinner → 5 logins (`mojombo`, `defunkt`, `pjhyett`, `wycats`, `ezmobius`).
2. Tap **defunkt** → `id = 2` and `avatarUrl = https://avatars.githubusercontent.com/u/2?v=4` appear under it.
3. Tap **Debug: load no-such-login-xyz** → `Server error: 404`.
4. **Failure path.** Turn on airplane mode, close and reopen the app → `No network`, `Failed retries: 0 / 3`, **Retry**.
5. Tap **Retry** three times → `1 / 3`, `2 / 3`, `3 / 3`. Retry disappears and **Open Wi-Fi settings** appears.
6. **Recovery path.** Tap **Open Wi-Fi settings**, turn airplane mode off, wait for the connection, press Back →
   the list loads again. Logcat shows `loaded 5 users, n reset to 0`.
7. **Optional.** Check out the `moshi` branch, run it, tap a login → same list and same detail.

Screenshots of every step (real runs on the emulator):

| Step | Screen |
|---|---|
| 1 loading | <img src="screenshots/07-loading.png" width="160"> |
| 1 list | <img src="screenshots/05-happy-path-5-users.png" width="160"> |
| 2 detail | <img src="screenshots/06-tap-login-path.png" width="160"> |
| 3 404 | <img src="screenshots/10-debug-404.png" width="160"> |
| 4 no network | <img src="screenshots/07-10-airplane-no-network.png" width="160"> |
| 5 n = 3 | <img src="screenshots/10-n3-open-wifi-settings.png" width="160"> |
| 6 Wi-Fi settings | <img src="screenshots/10-wifi-settings-opened.png" width="160"> |
| 6 recovered | <img src="screenshots/10-recovered-after-settings.png" width="160"> |
| 7 Moshi | <img src="screenshots/10-optional-moshi.png" width="160"> |

</details>

## How a call travels from the interface to the server

```text
UsersScreen                LaunchedEffect(Unit) { vm.load() }. The screen only collects vm.state.
   │
UsersViewModel             viewModelScope.launch { safeApiCall { service.users(5) } }  (starts on Main)
   │
GitHubService (interface)  Retrofit made this object with a dynamic Proxy in ApiInstance.createService().
   │                       Calling users(5) reads the annotations once and caches them:
   │                       @GET("/users") + @Query("per_page") 5  →  GET https://api.github.com/users?per_page=5
   │                       Because the function is `suspend`, Retrofit enqueues the call and suspends the coroutine.
   │                       Main is free while we wait.
   │
OkHttpClient               The request goes through the interceptor chain on an OkHttp worker thread:
   │                       [AuthInterceptor if enabled] → HttpLoggingInterceptor (BASIC: "--> GET …")
   │                       → retry/redirect → bridge (adds Host, Accept-Encoding: gzip …) → cache
   │                       → connect (DNS, TLS) → network.
   ▼
api.github.com             answers 200 with a JSON array (or 404, or nothing at all when offline)
   │
OkHttpClient               HttpLoggingInterceptor logs "<-- 200 … (2489ms)" and the response goes back up the chain.
   │
Converter (Gson)           Retrofit sees the return type List<User> and asks GsonConverterFactory for a converter.
   │                       Gson reads the body: "avatar_url" → avatarUrl via @SerializedName; unknown keys
   │                       (html_url, type, …) are skipped.
   │
Retrofit                   Resumes the coroutine with List<User>. A non-2xx code is thrown as HttpException(code);
   │                       a connection problem is thrown as IOException.
   │
safeApiCall                Turns that into ApiResult.Success / HttpError(code) / NetworkError.
   │
UsersViewModel             Maps it to UiState.Success(users) or UiState.Error("No network" / "Server error: 404")
   │                       and writes it to the StateFlow.
   ▼
UsersScreen                recomposes: CircularProgressIndicator → LazyColumn(key = id) or the error block.
```

## Items 1–10: what was done and what was observed

### 1. Dependencies and permission
[`gradle/libs.versions.toml`](gradle/libs.versions.toml) pins `retrofit = "2.9.0"` (Retrofit and converter-gson) and
`okhttp = "4.10.0"` (logging-interceptor). [`app/build.gradle.kts`](app/build.gradle.kts) uses them.
[`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) has `<uses-permission android:name="android.permission.INTERNET" />`.
Gradle sync and build pass.

### 2. Model `User`
[`User.kt`](app/src/main/java/uz/ttpu/retrofitlab/data/User.kt): `@SerializedName("avatar_url") val avatarUrl`.
- `html_url`, `type`, `site_admin` and the rest are not in `User` → ignored, no crash
  (test `users_maps_avatar_url_and_ignores_unknown_keys`).
- **Misspelled property `avatarUrll`** (no annotation): no crash, the value is **null**. On screen:
  `avatarUrl = null` under `mojombo` → [screenshot](screenshots/02-misspelled-avatarUrll-null.png). Then fixed back.
  It's null rather than a crash because Gson creates the object without calling the Kotlin constructor and
  only fills the fields whose names match.

### 3. Interface `GitHubService`
[`GitHubService.kt`](app/src/main/java/uz/ttpu/retrofitlab/data/GitHubService.kt):
`@GET("/users") suspend fun users(...): List<User>` and `@GET("/users/{login}") suspend fun user(@Path("login") login: String): User`.

### 4. Retrofit builder
`baseUrl("https://api.github.com/")` + `GsonConverterFactory` → the service is created and works.

**Without the trailing slash, observed on the emulator:**
- `"https://api.github.com"` (host only): **no crash.** The app loaded the 5 users normally. OkHttp's `HttpUrl`
  parses a bare host as path `/`, so Retrofit sees a URL that already ends in `/`.
- `"https://api.github.com/v3"` (with a path): **crash** on start. Logcat:
  ```
  E/AndroidRuntime: FATAL EXCEPTION: main
  E/AndroidRuntime: java.lang.RuntimeException: java.lang.reflect.InvocationTargetException
  E/AndroidRuntime: Caused by: java.lang.IllegalArgumentException: baseUrl must end in /: https://api.github.com/v3
  E/AndroidRuntime:     at uz.ttpu.retrofitlab.data.ApiInstance.buildRetrofit(ApiInstance.kt:52)
  E/AndroidRuntime:     at uz.ttpu.retrofitlab.data.ApiInstance.getRetrofit(ApiInstance.kt:43)
  E/AndroidRuntime:     at uz.ttpu.retrofitlab.data.ApiInstance.createService(ApiInstance.kt:47)
  ```
  (Line numbers are from the run, before two comments above `BASE_URL` were reworded.) Then fixed back to
  `https://api.github.com/`. Both cases are also unit tests
  (`base_url_with_path_but_no_trailing_slash_throws`, `host_only_base_url_without_slash_is_accepted`).

### 5. Load users in the ViewModel
[`UsersViewModel.kt`](app/src/main/java/uz/ttpu/retrofitlab/ui/UsersViewModel.kt): `load()` uses `viewModelScope` and
writes to `StateFlow<UiState>`. [`UsersScreen.kt`](app/src/main/java/uz/ttpu/retrofitlab/ui/UsersScreen.kt) calls
`LaunchedEffect(Unit) { vm.load() }` and shows `LazyColumn` with `items(users, key = { it.id })`. The screen never
touches Retrofit.

**Exception without the INTERNET line: `java.lang.SecurityException`**
```
I/okhttp.OkHttpClient: <-- HTTP FAILED: java.lang.SecurityException: Permission denied (missing INTERNET permission?)
E/AndroidRuntime: FATAL EXCEPTION: OkHttp Dispatcher
E/AndroidRuntime: java.lang.SecurityException: Permission denied (missing INTERNET permission?)
E/AndroidRuntime:     at java.net.Inet6AddressImpl.lookupHostByName(Inet6AddressImpl.java:150)
E/AndroidRuntime: Caused by: android.system.GaiException: android_getaddrinfo failed: EAI_NODATA (No address associated with hostname)
E/AndroidRuntime: Caused by: android.system.ErrnoException: android_getaddrinfo failed: EPERM (Operation not permitted)
```
The app crashed ("RetrofitLab keeps stopping", [screenshot](screenshots/05-no-internet-permission.png)) even though
`safeApiCall` catches exceptions. `SecurityException` is not an `IOException`, so OkHttp 4.10 rethrows it on its own
`OkHttp Dispatcher` thread, outside our coroutine. The coroutine only received
`IOException: canceled due to java.lang.SecurityException`. Then the line was put back.

### 6. `@Query` and `@Path`
`users(@Query("per_page") perPage: Int = 5)` → Logcat shows `GET https://api.github.com/users?per_page=5` and the list
has exactly 5 items. Tapping a login calls `user(login)` → `GET https://api.github.com/users/defunkt` → `id = 2` and
`avatarUrl` are shown under it ([screenshot](screenshots/06-tap-login-path.png)).

### 7. `UiState`
[`UiState.kt`](app/src/main/java/uz/ttpu/retrofitlab/ui/UiState.kt): `Loading` → `CircularProgressIndicator`,
`Success(users)` → list, `Error(message)` → message text. An `IOException` becomes `Error("No network")`.

### 8. `ApiInstance`
[`ApiInstance.kt`](app/src/main/java/uz/ttpu/retrofitlab/data/ApiInstance.kt): `private val retrofit by lazy { … }` and
`createService(GitHubService::class.java)`. The ViewModel gets its service from it. **Find in Files `Retrofit.Builder`
in `app/src/main` → exactly one result:**
```
app/src/main/java/uz/ttpu/retrofitlab/data/ApiInstance.kt:55:        Retrofit.Builder()
```

### 9. Logging
`buildConfig = true` is in `buildFeatures` (AGP 8+ needs it for `BuildConfig.DEBUG`).
- **Debug build → `Level.BASIC`:**
  ```
  I/okhttp.OkHttpClient: --> GET https://api.github.com/users?per_page=5
  I/okhttp.OkHttpClient: <-- 200 https://api.github.com/users?per_page=5 (3743ms, unknown-length body)
  ```
- **Release build → `Level.NONE`:** I installed `assembleRelease`, signed with the debug key, and opened the app. The
  list loaded, and Logcat had **no `okhttp` lines at all**. The only line was the app's own
  `D/UsersViewModel: loaded 5 users, n reset to 0`.
- **Optional: `AuthInterceptor` with a fake token + `Level.HEADERS`** (set `USE_FAKE_AUTH = true`):
  ```
  I/okhttp.OkHttpClient: --> GET https://api.github.com/users?per_page=5
  I/okhttp.OkHttpClient: Authorization: Bearer fake-token-123
  I/okhttp.OkHttpClient: --> END GET
  I/okhttp.OkHttpClient: <-- 401 https://api.github.com/users?per_page=5 (1977ms)
  ```
  GitHub rejects the fake token with 401, so the screen shows `Server error: 401`
  ([screenshot](screenshots/09-optional-fake-token-401.png)). This is why it is off by default.

### 10. Errors and retry
[`ApiResult.kt`](app/src/main/java/uz/ttpu/retrofitlab/data/ApiResult.kt): `safeApiCall` returns `Success`,
`NetworkError` (IOException), `HttpError(code)` (HttpException) or `UnknownError`. It rethrows
`CancellationException`, so `viewModelScope` can still cancel.

Observed on the emulator:
- **Airplane mode on** → `UnknownHostException` (an `IOException`) → `NetworkError` → `No network` and **Retry**:
  ```
  I/okhttp.OkHttpClient: <-- HTTP FAILED: java.net.UnknownHostException: Unable to resolve host "api.github.com": No address associated with hostname
  D/UsersViewModel: load failed: NetworkError(cause=java.net.UnknownHostException: …), n=0
  D/UsersViewModel: load failed: NetworkError(…), n=1
  D/UsersViewModel: load failed: NetworkError(…), n=2
  D/UsersViewModel: load failed: NetworkError(…), n=3
  ```
  At n = 3 Retry is hidden and **Open Wi-Fi settings** is shown. It opens `Settings$WifiSettingsActivity`.
- **Debug button** → `GET /users/no-such-login-xyz` → `<-- 404` → `HttpError(404)` → `Server error: 404`.
- **Airplane mode off + Retry** (at n = 1) → the list loads and `loaded 5 users, n reset to 0`.
  Coming back from Wi-Fi settings at n = 3 also reloads, via `ON_RESUME`, and resets n.
- **Optional: Moshi**, on the [`moshi`](https://github.com/javlonovdev/Retrofit/tree/moshi) branch. I removed converter-gson, added `converter-moshi`
  2.9.0 and `moshi-kotlin`, and changed `@SerializedName` to `@Json(name = "avatar_url")`. `GitHubService` is
  unchanged. The app works the same (list + detail, [screenshot](screenshots/10-optional-moshi.png)) and all 15 tests pass.

**What n counts:** failed taps on Retry. The first automatic load doesn't count, so the screen shows
`Failed retries: 0 / 3` on the first error.

## Not covered

- The demo video itself. Recording on the software-rendered emulator slowed it down too much for a clean 40 s
  take, so the scenario and screenshots are above and the video still needs to be recorded.
- Android Studio's "Find in Files" window. The result above is the same search done with `grep`.
