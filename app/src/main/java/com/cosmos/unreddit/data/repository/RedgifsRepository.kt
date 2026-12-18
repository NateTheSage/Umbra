package com.cosmos.unreddit.data.repository

import com.cosmos.unreddit.data.remote.api.redgifs.RedgifsApi
import com.cosmos.unreddit.data.remote.api.redgifs.RedgifsToken
import com.cosmos.unreddit.data.remote.api.redgifs.model.Item
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RedgifsRepository @Inject constructor(
    private val redgifsApi: RedgifsApi,
    private val redgifsToken: RedgifsToken,
) {

    fun getRedgifsGif(id: String): Flow<Item> = flow {
        val item = try {
            redgifsApi.getGif(redgifsToken.getAuthorization(), id)
        } catch (e: HttpException) {
            // An expired or revoked token: get a new one and try once more.
            if (e.code() != 401 && e.code() != 403) throw e
            redgifsApi.getGif(redgifsToken.getAuthorization(forceRefresh = true), id)
        }
        emit(item)
    }
}
