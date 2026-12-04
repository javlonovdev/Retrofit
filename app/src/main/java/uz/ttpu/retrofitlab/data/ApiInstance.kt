package uz.ttpu.retrofitlab.data

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import uz.ttpu.retrofitlab.BuildConfig

/**
 * Item 8. The only place in the project that builds Retrofit (Find in Files for the builder → 1 result, in buildRetrofit).
 * `by lazy` builds it on first use and then reuses the same instance (and its OkHttp connection pool).
 */
object ApiInstance {

    /**
     * Item 4. Keep the trailing "/". A base URL with a path and no slash ("https://api.github.com/v3")
     * makes build() throw IllegalArgumentException; a bare host ("https://api.github.com") is accepted,
     * because OkHttp's HttpUrl adds the "/" itself (see README, item 4).
     */
    const val BASE_URL = "https://api.github.com/"

    /** Item 9 (optional part). Off by default: GitHub answers 401 to a fake token (seen in Logcat, see README). */
    private const val USE_FAKE_AUTH = false

    /** Item 9. BASIC in debug builds, NONE in release builds. */
    fun loggingLevel(debug: Boolean = BuildConfig.DEBUG): HttpLoggingInterceptor.Level = when {
        !debug -> HttpLoggingInterceptor.Level.NONE
        USE_FAKE_AUTH -> HttpLoggingInterceptor.Level.HEADERS
        else -> HttpLoggingInterceptor.Level.BASIC
    }

    /** Adds a header to every request. The token is fake; real tokens must never be in the repo. */
    class AuthInterceptor(private val token: String) : Interceptor {
        override fun intercept(chain: Interceptor.Chain) = chain.proceed(
            chain.request().newBuilder().header("Authorization", "Bearer $token").build()
        )
    }

    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .apply { if (USE_FAKE_AUTH) addInterceptor(AuthInterceptor("fake-token-123")) }
            .addInterceptor(HttpLoggingInterceptor().setLevel(loggingLevel()))
            .build()
    }

    private val retrofit: Retrofit by lazy {
        buildRetrofit(BASE_URL, okHttp)
    }

    fun <T> createService(service: Class<T>): T = retrofit.create(service)

    /** Also used by the tests with a MockWebServer URL, so the builder code still exists only once. */
    fun buildRetrofit(baseUrl: String, client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
}
