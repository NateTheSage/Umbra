package com.cosmos.unreddit.data.remote.api.reddit.source

import java.io.IOException

/**
 * The source can't do this kind of request at all (e.g. Redlib has no user search).
 * The router tries the next source without counting it as a failure.
 */
open class UnsupportedBySourceException(message: String) : IOException(message)

/** Redlib was in the chain, but the user hasn't added an instance. */
class NoRedlibInstanceException : UnsupportedBySourceException("No Redlib instance added")
