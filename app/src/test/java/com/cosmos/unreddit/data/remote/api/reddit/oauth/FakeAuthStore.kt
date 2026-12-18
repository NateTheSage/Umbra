package com.cosmos.unreddit.data.remote.api.reddit.oauth

class FakeAuthStore(
    var identity: DeviceIdentity? = null,
    var token: RedditToken? = null
) : RedditAuthStore {
    var tokenSaves = 0

    override suspend fun loadIdentity() = identity
    override suspend fun saveIdentity(identity: DeviceIdentity) {
        this.identity = identity
    }

    override suspend fun loadToken() = token
    override suspend fun saveToken(token: RedditToken?) {
        this.token = token
        tokenSaves++
    }
}

val TEST_VERSIONS = listOf("Version 2024.47.0/Build 2029755")
