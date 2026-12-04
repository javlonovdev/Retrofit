package uz.ttpu.retrofitlab.data

import com.squareup.moshi.Json

/**
 * moshi branch: same model, @Json instead of Gson's @SerializedName.
 * Unknown keys are still skipped. Unlike Gson, Moshi's Kotlin adapter calls the constructor, so a
 * missing key for a non-null property without a default fails with JsonDataException instead of a hidden null.
 */
data class User(
    val id: Long,
    val login: String,
    @Json(name = "avatar_url") val avatarUrl: String?,
)
