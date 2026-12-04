package uz.ttpu.retrofitlab

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uz.ttpu.retrofitlab.data.ApiInstance
import uz.ttpu.retrofitlab.data.ApiResult
import uz.ttpu.retrofitlab.data.GitHubService
import uz.ttpu.retrofitlab.data.User
import uz.ttpu.retrofitlab.data.safeApiCall
import java.util.concurrent.TimeUnit

/** Item 2: User with a typo in the property name and no @SerializedName. (Top-level, as the reflective adapter needs it.) */
private data class Typo(val id: Long, val login: String, val avatarUrll: String?)

/** Items 2, 3, 4, 6, 9, 10 against a local fake server — no real GitHub requests. */
class GitHubServiceTest {

    private lateinit var server: MockWebServer
    private lateinit var service: GitHubService

    private val usersJson = """
        [
          {"login":"mojombo","id":1,"avatar_url":"https://avatars.githubusercontent.com/u/1?v=4",
           "html_url":"https://github.com/mojombo","type":"User","site_admin":false},
          {"login":"defunkt","id":2,"avatar_url":"https://avatars.githubusercontent.com/u/2?v=4",
           "html_url":"https://github.com/defunkt","type":"User","site_admin":false}
        ]
    """.trimIndent()

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        service = ApiInstance.buildRetrofit(server.url("/").toString(), client).create(GitHubService::class.java)
    }

    @After fun tearDown() = server.shutdown()

    @Test fun users_maps_avatar_url_and_ignores_unknown_keys() = runTest {
        server.enqueue(MockResponse().setBody(usersJson))
        val users = service.users()
        assertEquals(
            listOf(
                User(1, "mojombo", "https://avatars.githubusercontent.com/u/1?v=4"),
                User(2, "defunkt", "https://avatars.githubusercontent.com/u/2?v=4"),
            ),
            users,
        )
    }

    @Test fun users_sends_per_page_query() = runTest {
        server.enqueue(MockResponse().setBody("[]"))
        service.users(5)
        assertEquals("/users?per_page=5", server.takeRequest().path)
    }

    @Test fun user_puts_login_into_the_path() = runTest {
        server.enqueue(MockResponse().setBody("""{"login":"octocat","id":583231,"avatar_url":"a"}"""))
        val user = service.user("octocat")
        assertEquals("/users/octocat", server.takeRequest().path)
        assertEquals(583231L, user.id)
    }

    /** Item 2 with Moshi: a misspelled nullable property is null, no crash. */
    @Test fun misspelled_property_is_null_not_a_crash() {
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val typo = moshi.adapter(Typo::class.java).fromJson("""{"login":"mojombo","id":1,"avatar_url":"x"}""")!!
        assertEquals("mojombo", typo.login)
        assertNull(typo.avatarUrll)
    }

    @Test fun http_404_becomes_HttpError() = runTest {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        assertEquals(ApiResult.HttpError(404), safeApiCall { service.user("no-such-login-xyz") })
    }

    @Test fun dropped_connection_becomes_NetworkError() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertTrue(safeApiCall { service.users() } is ApiResult.NetworkError)
    }

    /** Item 4: a base URL with a path must end in "/". */
    @Test fun base_url_with_path_but_no_trailing_slash_throws() {
        val e = assertThrows(IllegalArgumentException::class.java) {
            ApiInstance.buildRetrofit("https://api.github.com/v3", OkHttpClient())
        }
        assertEquals("baseUrl must end in /: https://api.github.com/v3", e.message)
    }

    /** Item 4, observed: a host-only URL is normalised to ".../" by HttpUrl, so it does NOT throw. */
    @Test fun host_only_base_url_without_slash_is_accepted() {
        val retrofit = ApiInstance.buildRetrofit("https://api.github.com", OkHttpClient())
        assertEquals("https://api.github.com/", retrofit.baseUrl().toString())
    }

    @Test fun logging_level_is_basic_in_debug_and_none_in_release() {
        assertEquals(HttpLoggingInterceptor.Level.BASIC, ApiInstance.loggingLevel(debug = true))
        assertEquals(HttpLoggingInterceptor.Level.NONE, ApiInstance.loggingLevel(debug = false))
    }
}
