package com.mozammil.verieon.ui.discovery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.ui.common.SkinWashBackground

/**
 * Moods & genres (Slice 2.6): the server's own category buttons,
 * grouped as "Moods & moments" and "Genres". Tapping one opens its
 * category page (real shelves from `/browse`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodsScreen(
    viewModel: MoodsViewModel = hiltViewModel(),
    onCategoryClick: (MoodCategory) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val moods by viewModel.moods.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    // Organisation pass, V4: the screen sits on the skin wash,
    // never plain black. This Box owns the incoming modifier.
    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
        item {
            Text(
                text = "Moods & genres",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        when {
            isLoading -> {
                item {
                    CircularProgressIndicator()
                }
            }
            error != null -> {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            error ?: "Could not load moods & genres",
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.load() }) { Text("Retry") }
                    }
                }
            }
            else -> {
                item {
                    CategoryGroup(
                        title = "Moods & moments",
                        categories = moods.moods,
                        onCategoryClick = onCategoryClick,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    CategoryGroup(
                        title = "Genres",
                        categories = moods.genres,
                        onCategoryClick = onCategoryClick,
                    )
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryGroup(
    title: String,
    categories: List<MoodCategory>,
    onCategoryClick: (MoodCategory) -> Unit,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow {
            categories.forEach { category ->
                AssistChip(
                    onClick = { onCategoryClick(category) },
                    label = { Text(category.name) },
                    modifier = Modifier.padding(end = 8.dp, bottom = 8.dp),
                )
            }
        }
    }
}
