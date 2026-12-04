package uz.ttpu.retrofitlab.data

import com.google.gson.annotations.SerializedName

/**
 * Item 2. Gson maps JSON keys to fields by name.
 * - "avatar_url" does not match a Kotlin name, so @SerializedName maps it to avatarUrl.
 * - Keys that User has no field for (html_url, type, ...) are skipped silently.
 * - avatarUrl is nullable on purpose: Gson builds objects without calling the Kotlin constructor,
 *   so a missing key leaves the field null even if the type said String (see README, item 2).
 */
data class User(
    val id: Long,
    val login: String,
    @SerializedName("avatar_url") val avatarUrl: String?,
)
