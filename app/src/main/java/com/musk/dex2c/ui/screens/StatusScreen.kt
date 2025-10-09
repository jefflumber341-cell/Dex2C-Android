package com.musk.dex2c.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.musk.dex2c.ui.viewmodels.Dex2CUiState
import com.musk.dex2c.ui.viewmodels.Dex2CViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(
    jobId: String,
    viewModel: Dex2CViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Auto-check status periodically when processing
    LaunchedEffect(jobId) {
        viewModel.checkStatus(jobId)

        // Poll for status updates every 5 seconds if still processing
        while (true) {
            delay(5000) // 5 seconds
            when (uiState) {
                is Dex2CUiState.ProcessingInProgress -> {
                    viewModel.checkStatus(jobId)
                }

                is Dex2CUiState.ProcessingComplete -> {
                    break // Stop polling when complete
                }

                else -> break
            }
        }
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
            // Unified Header Section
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
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header with back button and title
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Processing Status",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Job ID: ${jobId.take(8)}...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = uiState !is Dex2CUiState.CheckingStatus && uiState !is Dex2CUiState.Downloading,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            IconButton(
                                onClick = { viewModel.checkStatus(jobId) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Refresh",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Content Section
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Job ID Display
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = "Job Info",
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Processing Job",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            jobId,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Status Display
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (uiState) {
                            is Dex2CUiState.CheckingStatus -> {
                                CircularProgressIndicator()
                                Text("Checking status...")
                            }

                            is Dex2CUiState.ProcessingInProgress -> {
                                val progressState = uiState as Dex2CUiState.ProcessingInProgress
                                CircularProgressIndicator()
                                Text(
                                    "Processing: ${progressState.status}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "Please wait while your APK is being processed...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "Large APKs may take up to 20 minutes to complete",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            is Dex2CUiState.ProcessingComplete -> {
                                val completeState = uiState as Dex2CUiState.ProcessingComplete
                                Text(
                                    "✅",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Text(
                                    "Processing Complete!",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                completeState.outputSize?.let {
                                    Text(
                                        "File Size: ${it / 1024} KB",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }

                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            viewModel.downloadApk(jobId)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Download Processed APK")
                                }
                            }

                            is Dex2CUiState.Downloading -> {
                                CircularProgressIndicator()
                                Text("Downloading file...")
                            }

                            is Dex2CUiState.DownloadComplete -> {
                                val downloadState = uiState as Dex2CUiState.DownloadComplete
                                Text(
                                    "📥",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Text(
                                    "Download Complete!",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                // Save file and show options
                                LaunchedEffect(downloadState) {
                                    try {
                                        // Check if external storage is available
                                        val state = Environment.getExternalStorageState()
                                        if (state != Environment.MEDIA_MOUNTED) {
                                            throw Exception("External storage not available")
                                        }

                                        // Save to public Downloads/Dex2C directory
                                        val publicDownloadsDir =
                                            Environment.getExternalStoragePublicDirectory(
                                                Environment.DIRECTORY_DOWNLOADS
                                            )
                                        val dex2cDir = File(publicDownloadsDir, "Dex2C").apply {
                                            if (!exists()) {
                                                mkdirs()
                                            }
                                        }

                                        if (!dex2cDir.exists()) {
                                            throw Exception("Could not create Dex2C directory")
                                        }

                                        val outputFile =
                                            File(dex2cDir, "processed_apk_${jobId}.apk")

                                        downloadState.responseBody.byteStream().use { input ->
                                            FileOutputStream(outputFile).use { output ->
                                                input.copyTo(output)
                                            }
                                        }

                                        // Show download location message
                                        val filePath =
                                            "📁 Saved to: Downloads/Dex2C/processed_apk_${jobId}.apk"
                                        // You could add this to a snackbar or state to show to user

                                        // Show download location or open file
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(
                                                Uri.fromFile(outputFile),
                                                "application/vnd.android.package-archive"
                                            )
                                            flags =
                                                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                                        }

                                        try {
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            // Handle case where no app can open APK files
                                            // File is still saved to Downloads/Dex2C directory
                                        }
                                    } catch (e: Exception) {
                                        // Handle download save error
                                    }
                                }

                                Button(
                                    onClick = onNavigateBack,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Process Another APK")
                                }
                            }

                            is Dex2CUiState.Error -> {
                                val errorState = uiState as Dex2CUiState.Error
                                Text(
                                    "❌",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Text(
                                    "Error",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    errorState.message,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                errorState.details?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.checkStatus(jobId) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Retry")
                                    }
                                    Button(
                                        onClick = onNavigateBack,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Back")
                                    }
                                }
                            }

                            else -> {
                                Button(
                                    onClick = { viewModel.checkStatus(jobId) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Check Status")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}