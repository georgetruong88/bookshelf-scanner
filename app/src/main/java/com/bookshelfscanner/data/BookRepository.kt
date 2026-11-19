package com.bookshelfscanner.data

import com.bookshelfscanner.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookRepository @Inject constructor(
    private val api: BooksApi,
    private val dao: BookDao
) {
    private val apiKey: String? = BuildConfig.GOOGLE_BOOKS_API_KEY.ifBlank { null }

    fun observeLibrary(): Flow<List<Book>> = dao.observeAll()

    suspend fun deleteFromLibrary(id: Long) = dao.delete(id)

    /**
     * Looks up each OCR'd spine text against Google Books and returns one
     * Book per input (matched = false if no result/lookup failed). Requests
     * are spaced out and retried on 429 since the unauthenticated per-IP
     * quota is easy to trip when scanning a shelf full of books at once.
     */
    suspend fun lookup(spineTexts: List<String>): List<Book> {
        val results = mutableListOf<Book>()
        for ((index, raw) in spineTexts.withIndex()) {
            if (index > 0) delay(250)
            results.add(lookupOne(raw))
        }
        return results
    }

    private suspend fun lookupOne(rawText: String): Book {
        val query = cleanQuery(rawText)
        if (query.isBlank()) return unmatchedBook(rawText)
        repeat(3) { attempt ->
            try {
                val response = api.search(query, apiKey = apiKey)
                val best = response.items?.firstOrNull { it.volumeInfo.title != null }
                return best?.toBook(rawText) ?: unmatchedBook(rawText)
            } catch (e: HttpException) {
                if (e.code() == 429 && attempt < 2) {
                    delay(1000L * (attempt + 1))
                } else {
                    return unmatchedBook(rawText)
                }
            } catch (e: Exception) {
                return unmatchedBook(rawText)
            }
        }
        return unmatchedBook(rawText)
    }

    suspend fun saveToLibrary(books: List<Book>): List<Long> =
        dao.insertAll(books.filter { it.matched })

    private fun cleanQuery(raw: String): String =
        raw.replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(120)
}
