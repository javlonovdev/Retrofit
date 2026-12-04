package uz.ttpu.retrofitlab.data

import retrofit2.HttpException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** Item 10. Every network call returns one of these instead of throwing. */
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    /** No connection, DNS failure, timeout, socket refused (IOException). */
    data class NetworkError(val cause: IOException) : ApiResult<Nothing>
    /** The server answered, but with a non-2xx code (Retrofit throws HttpException). */
    data class HttpError(val code: Int) : ApiResult<Nothing>
    /** Anything else, e.g. the JSON did not match the model. */
    data class UnknownError(val cause: Throwable) : ApiResult<Nothing>
}

suspend fun <T> safeApiCall(call: suspend () -> T): ApiResult<T> =
    try {
        ApiResult.Success(call())
    } catch (e: CancellationException) {
        throw e // never swallow cancellation, or viewModelScope cannot stop the coroutine
    } catch (e: IOException) {
        ApiResult.NetworkError(e)
    } catch (e: HttpException) {
        ApiResult.HttpError(e.code())
    } catch (e: Exception) {
        ApiResult.UnknownError(e)
    }
