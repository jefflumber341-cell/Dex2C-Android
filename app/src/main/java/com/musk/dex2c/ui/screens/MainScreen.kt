package com.musk.dex2c.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.musk.dex2c.data.models.ProcessingOptions
import com.musk.dex2c.ui.viewmodels.Dex2CUiState
import com.musk.dex2c.ui.viewmodels.Dex2CViewModel
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun ProcessingOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MainScreen(
    viewModel: Dex2CViewModel = hiltViewModel(),
    onNavigateToStatus: (String) -> Unit = {},
    onNavigateToFilterBuilder: (String?) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val processingOptions by viewModel.processingOptions.collectAsState()
    val selectedFile by viewModel.selectedFile.collectAsState()

    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // File picker launcher
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            try {
                // Convert URI to File
                val inputStream = context.contentResolver.openInputStream(uri)
                val tempFile = File.createTempFile("apk_upload", ".apk", context.cacheDir)
                inputStream?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }
                viewModel.setSelectedFile(tempFile)
            } catch (e: Exception) {
                // Handle error
                viewModel.setSelectedFile(null)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        floatingActionButton = {
            AnimatedVisibility(
                visible = selectedFile != null,
                enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                exit = fadeOut() + scaleOut()
            ) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.processApk() },
                    icon = {
                        AnimatedContent(
                            targetState = uiState is Dex2CUiState.Processing,
                            transitionSpec = {
                                fadeIn() + scaleIn() with fadeOut() + scaleOut()
                            }
                        ) { isProcessing ->
                            Icon(
                                if (isProcessing) Icons.Default.HourglassEmpty
                                else Icons.Default.PlayArrow,
                                "Process APK"
                            )
                        }
                    },
                    text = {
                        AnimatedContent(
                            targetState = uiState is Dex2CUiState.Processing,
                            transitionSpec = {
                                fadeIn() + scaleIn() with fadeOut() + scaleOut()
                            }
                        ) { isProcessing ->
                            Text(
                                if (isProcessing) "Processing..."
                                else "Process APK"
                            )
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.clip(MaterialTheme.shapes.large)
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
        ) {
            // Integrated Header Section
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Logo/Icon Section
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                Icons.Filled.Android,
                                contentDescription = "Dex2C Logo",
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    // Title Section
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Dex2C",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "APK Processor",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Transform Android APKs with advanced compilation",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    // Reset Button
                    OutlinedButton(
                        onClick = { viewModel.reset() },
                        modifier = Modifier.align(Alignment.End),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reset")
                    }
                }
            }

            // Content Sections with improved spacing
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // File Selection Section
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Android,
                                contentDescription = "APK File",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "APK File Selection",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        selectedFile?.let { file ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            "Size: ${file.length() / 1024} KB",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                alpha = 0.7f
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = { filePickerLauncher.launch("application/vnd.android.package-archive") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                if (selectedFile != null) Icons.Default.Edit else Icons.Default.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (selectedFile != null) "Change APK File" else "Select APK File")
                        }
                    }
                }

                // Processing Options Section
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Processing Options",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Processing Options",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Basic Options
                        ProcessingOptionRow(
                            title = "Enable String Obfuscation",
                            subtitle = "Obfuscate strings in the APK (-p flag)",
                            checked = processingOptions.obfuscate ?: false,
                            onCheckedChange = { checked ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(obfuscate = checked)
                                )
                            }
                        )

                        ProcessingOptionRow(
                            title = "Dynamic Register Natives",
                            subtitle = "Export native methods using RegisterNatives (-d flag)",
                            checked = processingOptions.dynamicRegister ?: false,
                            onCheckedChange = { checked ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(dynamicRegister = checked)
                                )
                            }
                        )

                        ProcessingOptionRow(
                            title = "Skip Synthetic Methods",
                            subtitle = "Skip synthetic methods in all classes",
                            checked = processingOptions.skipSynthetic ?: false,
                            onCheckedChange = { checked ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(skipSynthetic = checked)
                                )
                            }
                        )

                        ProcessingOptionRow(
                            title = "No Build",
                            subtitle = "Do not build the compiled code",
                            checked = processingOptions.noBuild ?: false,
                            onCheckedChange = { checked ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(noBuild = checked)
                                )
                            }
                        )

                        ProcessingOptionRow(
                            title = "Force Keep Libraries",
                            subtitle = "Forcefully keep the lib abis defined in Application.mk",
                            checked = processingOptions.forceKeepLibs ?: false,
                            onCheckedChange = { checked ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(forceKeepLibs = checked)
                                )
                            }
                        )

                        ProcessingOptionRow(
                            title = "Disable Signing",
                            subtitle = "Disable APK signing",
                            checked = processingOptions.disableSigning ?: false,
                            onCheckedChange = { checked ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(disableSigning = checked)
                                )
                            }
                        )
                    }
                }

                // Advanced Options Section - String Inputs
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Build,
                                contentDescription = "Advanced Options",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Advanced Options",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                    OutlinedTextField(
                        value = if ((processingOptions.filter?.lines()?.size ?: 0) > 1) {
                            "${processingOptions.filter?.lines()?.size ?: 0} rules configured"
                        } else {
                            processingOptions.filter ?: ""
                        },
                        onValueChange = { /* Read-only, navigate to builder */ },
                        label = { Text("Method Filters Configuration") },
                        placeholder = { Text("Tap to build filter rules") },
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = true,
                        trailingIcon = {
                            IconButton(onClick = { onNavigateToFilterBuilder(processingOptions.filter) }) {
                                Icon(Icons.Default.Build, contentDescription = "Build Filters")
                            }
                        },
                        supportingText = {
                            Text(
                                if (processingOptions.filter?.isNotBlank() == true) {
                                    "${processingOptions.filter?.lines()?.size ?: 0} filter rules • Tap to edit"
                                } else {
                                    "Tap the build icon to create filter rules"
                                }
                            )
                        }
                    )

                        OutlinedTextField(
                            value = processingOptions.customLoader ?: "",
                            onValueChange = { value ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(customLoader = value.ifBlank { null })
                                )
                            },
                            label = { Text("Custom Loader Class") },
                            placeholder = { Text("amimo.dcc.DccApplication") },
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = { Text("Loader class, default: amimo.dcc.DccApplication") }
                        )

                        OutlinedTextField(
                            value = processingOptions.sourceDir ?: "",
                            onValueChange = { value ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(sourceDir = value.ifBlank { null })
                                )
                            },
                            label = { Text("Source Directory") },
                            placeholder = { Text("Output directory for compiled C++ code") },
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = { Text("The compiled cpp code output directory") }
                        )

                        OutlinedTextField(
                            value = processingOptions.projectArchive ?: "",
                            onValueChange = { value ->
                                viewModel.updateProcessingOptions(
                                    processingOptions.copy(projectArchive = value.ifBlank { null })
                                )
                            },
                            label = { Text("Project Archive") },
                            placeholder = { Text("Output zip file path") },
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = { Text("Converted cpp code, compressed as zip output file") }
                        )
                    }
                }

                // Status Section
                when (uiState) {
                    is Dex2CUiState.Processing -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shadowElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    "Processing APK...",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    "This may take several minutes depending on APK size",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(
                                        alpha = 0.7f
                                    ),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }

                    is Dex2CUiState.ProcessingComplete -> {
                        val completeState = uiState as Dex2CUiState.ProcessingComplete
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shadowElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Success",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "Processing Complete!",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                // Show file sizes if available
                                if (completeState.inputSize != null || completeState.outputSize != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        completeState.inputSize?.let {
                                            Text(
                                                "Input: ${(it / 1024.0).roundToInt()} KB",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                    alpha = 0.8f
                                                )
                                            )
                                        }
                                        completeState.outputSize?.let {
                                            Text(
                                                "Output: ${(it / 1024.0).roundToInt()} KB",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                    alpha = 0.8f
                                                )
                                            )
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onNavigateToStatus(completeState.jobId) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        Icons.Default.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Check Status & Download")
                                }
                            }
                        }
                    }

                    is Dex2CUiState.Error -> {
                        val errorState = uiState as Dex2CUiState.Error
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.errorContainer,
                            shadowElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Error,
                                        contentDescription = "Error",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        "Error",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    errorState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                errorState.details?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(
                                            alpha = 0.7f
                                        )
                                    )
                                }
                                OutlinedButton(
                                    onClick = { viewModel.reset() },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Try Again")
                                }
                            }
                        }
                    }

                    else -> {
                        // Idle state - no card needed, FAB handles the action
                    }
                }

                // Bottom spacing for FAB
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }

}
