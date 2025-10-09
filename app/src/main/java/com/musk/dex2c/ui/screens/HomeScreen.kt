package com.musk.dex2c.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Data class for app functions/features
 */
data class AppFunction(
    val id: String,
    val title: String,
    val description: String,
    val icon: @Composable () -> Unit,
    val gradient: Brush,
    val isEnabled: Boolean = true
)

/**
 * Home screen with list of app functions
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun HomeScreen(
    onFunctionClick: (String) -> Unit,
    onNavigateToHistory: () -> Unit = {}
) {
    val functions = remember {
        listOf(
            AppFunction(
                id = "dex2c",
                title = "Dex2C",
                description = "Convert Android APKs to C++ code using advanced compilation techniques",
                icon = {
                    Icon(
                        Icons.Filled.Android,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp)
                    )
                },
                gradient = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF3F51B5), // Indigo
                        Color(0xFF2196F3)  // Blue
                    )
                )
            ),
            AppFunction(
                id = "history",
                title = "Processing History",
                description = "View all your previous APK processing jobs and results",
                icon = {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp)
                    )
                },
                gradient = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF4CAF50), // Green
                        Color(0xFF8BC34A)  // Light Green
                    )
                )
            ),
            AppFunction(
                id = "settings",
                title = "Settings",
                description = "Configure app preferences and default options",
                icon = {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp)
                    )
                },
                gradient = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF607D8B), // Blue Grey
                        Color(0xFF9E9E9E)  // Grey
                    )
                ),
                isEnabled = false // Not implemented yet
            ),
            AppFunction(
                id = "about",
                title = "About",
                description = "Learn more about Dex2C and its capabilities",
                icon = {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp)
                    )
                },
                gradient = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFFF9800), // Orange
                        Color(0xFFFFC107)  // Amber
                    )
                ),
                isEnabled = true
            )
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            // Minimal top bar with just status bar padding
            Spacer(modifier = Modifier.statusBarsPadding())
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
        ) {
            // Unified Header and Welcome Section
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // App Logo and Title
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    Icons.Filled.Android,
                                    contentDescription = "Dex2C Logo",
                                    modifier = Modifier.size(28.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Dex2C Suite",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Android APK Processing Platform",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Welcome Message
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Welcome",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Choose a function below to get started with Android APK processing, analysis, and management",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.2f
                        )
                    }
                }
            }

            // Functions Section Header
            Text(
                "Available Functions",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )

            // Functions List
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                functions.forEach { function ->
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + slideInVertically()
                    ) {
                        FunctionCard(
                            function = function,
                            onClick = {
                                when (function.id) {
                                    "history" -> onNavigateToHistory()
                                    else -> onFunctionClick(function.id)
                                }
                            }
                        )
                    }
                }

                // Bottom spacing
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

/**
 * Card component for each app function
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FunctionCard(
    function: AppFunction,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large),
        onClick = onClick,
        enabled = function.isEnabled,
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            // Background gradient
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.large)
                    .then(
                        if (function.isEnabled) {
                            Modifier.background(function.gradient)
                        } else {
                            Modifier.background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFF9E9E9E), // Disabled grey
                                        Color(0xFFBDBDBD)
                                    )
                                )
                            )
                        }
                    )
            )

            // Content
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Icon
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = Color.White.copy(alpha = 0.2f),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides Color.White
                        ) {
                            function.icon()
                        }
                    }
                }

                // Text content
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            function.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )

                        if (!function.isEnabled) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = Color.White.copy(alpha = 0.8f)
                            ) {
                                Text(
                                    "Soon",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.Black,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        function.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f),
                        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.1f
                    )
                }

                // Arrow indicator
                if (function.isEnabled) {
                    Icon(
                        Icons.Default.ArrowForward,
                        contentDescription = "Navigate",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Disabled overlay
            if (!function.isEnabled) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black.copy(alpha = 0.3f),
                    shape = MaterialTheme.shapes.large
                ) {}
            }
        }
    }
}

