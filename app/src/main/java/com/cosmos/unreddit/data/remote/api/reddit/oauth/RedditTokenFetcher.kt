package com.cosmos.unreddit.data.remote.api.reddit.oauth

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import com.squareup.moshi.Moshi
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Base64

/**
 * Asks Reddit for an anonymous token the way the official Android app does before
 * anyone signs in: a "logged-out ID" (loid) token. No account or user credentials are
 * involved; the only client ID is the app's own, which is public.
 */
class RedditTokenFetcher(
    private val client: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
    private val tokenUrl: HttpUrl = TOKEN_URL.toHttpUrl()
) {

    suspend fun fetch(identity: DeviceIdentity, previous: RedditToken? = null): RedditToken {
        val credentials = Base64.getEncoder()
            .encodeToString("$ANDROID_CLIENT_ID:".toByteArray(Charsets.UTF_8))

        val request = Request.Builder()
            .url(tokenUrl)
            .apply {
                identity.headers().forEach { (name, value) -> header(name, value) }
                previous?.loid?.let { header(HEADER_LOID, it) }
                previous?.session?.let { header(HEADER_SESSION, it) }
            }
            .header("Authorization", "Basic $credentials")
            .post(SCOPES_BODY.toRequestBody(JSON))
            .build()

        client.newCall(request).await().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) {
                throw TokenException("Token request failed with HTTP ${response.code}")
            }

            val json = try {
                responseAdapter.fromJson(body)
            } catch (e: JsonDataException) {
                throw TokenException("Token response has an unexpected shape", e)
            } catch (e: JsonEncodingException) {
                throw TokenException("Token response is not JSON", e)
            }

            val accessToken = json?.accessToken.orEmpty()
            val expiresIn = json?.expiresIn ?: -1
            if (accessToken.isEmpty() || expiresIn <= 0) {
                throw TokenException("Token response has no usable token")
            }

            return RedditToken(
                accessToken = accessToken,
                expiresAtMillis = clock() + expiresIn * 1000,
                loid = response.header(HEADER_LOID) ?: previous?.loid,
                session = response.header(HEADER_SESSION) ?: previous?.session
            )
        }
    }

    @JsonClass(generateAdapter = true)
    internal data class TokenResponse(
        @Json(name = "access_token") val accessToken: String?,
        @Json(name = "expires_in") val expiresIn: Long?
    )

    class TokenException(message: String, cause: Throwable? = null) : IOException(message, cause)

    companion object {
        const val TOKEN_URL = "https://www.reddit.com/auth/v2/oauth/access-token/loid"

        /** Public OAuth client ID of the official Reddit Android app. */
        const val ANDROID_CLIENT_ID = "ohXpoqrZYub1kg"

        const val HEADER_LOID = "x-reddit-loid"
        const val HEADER_SESSION = "x-reddit-session"

        private const val SCOPES_BODY = """{"scopes":["*","email","pii"]}"""
        private val JSON = "application/json; charset=UTF-8".toMediaType()

        private val responseAdapter = Moshi.Builder().build().adapter(TokenResponse::class.java)
    }
}
