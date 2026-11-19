package com.bookshelfscanner.ui.detail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bookshelfscanner.ui.ScanViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailScreen(
    viewModel: ScanViewModel,
    onBack: () -> Unit
) {
    val book by viewModel.selectedBook.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(book?.title ?: "Book") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        val b = book ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Row {
                AsyncImage(
                    model = b.thumbnailUrl,
                    contentDescription = b.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 110.dp, height = 160.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (b.authors.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(b.authors.joinToString(", "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (b.averageRating != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("${b.averageRating} (${b.ratingsCount ?: 0})")
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            InfoRow("Publisher", b.publisher)
            InfoRow("Published", b.publishedDate)
            InfoRow("Pages", b.pageCount?.toString())
            InfoRow("ISBN-13", b.isbn13)
            InfoRow("ISBN-10", b.isbn10)
            if (b.categories.isNotEmpty()) InfoRow("Categories", b.categories.joinToString(", "))

            if (!b.description.isNullOrBlank()) {
                Spacer(Modifier.height(16.dp))
                Text("Description", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(b.description)
            }

            Spacer(Modifier.height(16.dp))
            Text("Scanned text", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "\"${b.rawOcrText}\"",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, modifier = Modifier.width(100.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.weight(1f))
    }
}
