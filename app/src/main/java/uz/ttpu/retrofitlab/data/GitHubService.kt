package uz.ttpu.retrofitlab.data

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Item 3 and item 6. Retrofit generates the implementation of this interface at runtime. */
interface GitHubService {

    /** GET /users?per_page=5 — always 5: GitHub allows 60 unauthenticated requests per hour per IP. */
    @GET("/users")
    suspend fun users(@Query("per_page") perPage: Int = PER_PAGE): List<User>

    /** GET /users/{login} — {login} is replaced with the (URL-encoded) argument. */
    @GET("/users/{login}")
    suspend fun user(@Path("login") login: String): User

    companion object {
        const val PER_PAGE = 5
    }
}
