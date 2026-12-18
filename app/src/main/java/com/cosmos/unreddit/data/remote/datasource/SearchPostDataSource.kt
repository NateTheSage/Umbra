package com.cosmos.unreddit.data.remote.datasource

import com.cosmos.unreddit.data.model.Sorting
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceRouter

class SearchPostDataSource(
    private val source: SourceRouter,
    query: String,
    sorting: Sorting
) : PostListDataSource(source, query, sorting) {

    override suspend fun getResponse(query: String, sorting: Sorting, after: String?): Listing {
        return source.searchPost(query, sorting.generalSorting, sorting.timeSorting, after)
    }
}
