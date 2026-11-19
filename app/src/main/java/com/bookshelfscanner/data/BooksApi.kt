package com.bookshelfscanner.data

import retrofit2.http.GET
import retrofit2.http.Query

interface BooksApi {
    @GET("volumes")
    suspend fun search(
        @Query("q") query: String,
        @Query("maxResults") maxResults: Int = 5,
        @Query("key") apiKey: String? = null
    ): BooksSearchResponse

    companion object {
        const val BASE_URL = "https://www.googleapis.com/books/v1/"
    }
}
