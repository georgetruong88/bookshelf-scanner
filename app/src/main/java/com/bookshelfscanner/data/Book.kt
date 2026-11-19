package com.bookshelfscanner.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters

@Entity(tableName = "books")
@TypeConverters(StringListConverter::class)
data class Book(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val authors: List<String> = emptyList(),
    val publisher: String? = null,
    val publishedDate: String? = null,
    val description: String? = null,
    val pageCount: Int? = null,
    val categories: List<String> = emptyList(),
    val averageRating: Double? = null,
    val ratingsCount: Int? = null,
    val thumbnailUrl: String? = null,
    val isbn13: String? = null,
    val isbn10: String? = null,
    val rawOcrText: String,
    val matched: Boolean,
    val scannedAt: Long = System.currentTimeMillis()
)

class StringListConverter {
    @TypeConverter
    fun fromList(value: List<String>): String = value.joinToString("|||")

    @TypeConverter
    fun toList(value: String): List<String> =
        if (value.isBlank()) emptyList() else value.split("|||")
}

fun VolumeItem.toBook(rawOcrText: String): Book {
    val info = volumeInfo
    val isbn13 = info.industryIdentifiers?.firstOrNull { it.type == "ISBN_13" }?.identifier
    val isbn10 = info.industryIdentifiers?.firstOrNull { it.type == "ISBN_10" }?.identifier
    return Book(
        title = info.title ?: rawOcrText,
        authors = info.authors ?: emptyList(),
        publisher = info.publisher,
        publishedDate = info.publishedDate,
        description = info.description,
        pageCount = info.pageCount,
        categories = info.categories ?: emptyList(),
        averageRating = info.averageRating,
        ratingsCount = info.ratingsCount,
        thumbnailUrl = info.imageLinks?.thumbnail?.replace("http://", "https://"),
        isbn13 = isbn13,
        isbn10 = isbn10,
        rawOcrText = rawOcrText,
        matched = true
    )
}

fun unmatchedBook(rawOcrText: String): Book = Book(
    title = rawOcrText,
    rawOcrText = rawOcrText,
    matched = false
)
