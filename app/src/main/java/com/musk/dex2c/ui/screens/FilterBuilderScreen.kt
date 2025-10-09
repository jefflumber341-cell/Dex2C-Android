package com.musk.dex2c.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.musk.dex2c.data.repository.ApkAnalysisResult
import com.musk.dex2c.data.repository.ApkAnalyzerRepository
import com.musk.dex2c.data.repository.ApkClassInfo
import com.musk.dex2c.ui.viewmodels.FilterBuilderViewModel
import java.io.File

/**
 * Data class for filter rules
 */
data class FilterRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val packageName: String = "",
    val className: String = "",
    val methodName: String = "",
    val isBlacklist: Boolean = false,
    val ruleType: FilterRuleType = FilterRuleType.CLASS_METHOD
)

/**
 * Types of filter rules
 */
enum class FilterRuleType(val displayName: String, val description: String) {
    CLASS_METHOD("Specific Method", "Protect one method in a class"),
    ALL_CLASS_METHODS("All Class Methods", "Protect all methods in a class"),
    PACKAGE_ALL("Package All", "Protect all classes and methods in package"),
    METHOD_ALL_CLASSES("Method in All Classes", "Protect method across all classes")
}

/**
 * Common Android methods for quick selection
 */
val commonAndroidMethods = listOf(
    "onCreate", "onStart", "onResume", "onPause", "onStop", "onDestroy",
    "onClick", "onTouch", "onLongClick", "run", "execute", "doInBackground"
)

/**
 * Tabs for filter builder
 */
enum class FilterBuilderTab(val displayName: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    MANUAL("Manual Rules", Icons.Default.Edit),
    APK_ANALYSIS("APK Analysis", Icons.Default.Android)
}

/**
 * Filter Builder Screen
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun FilterBuilderScreen(
    currentFilter: String = "",
    selectedApkFile: File? = null,
    onSaveFilter: (String) -> Unit,
    onNavigateBack: () -> Unit = {},
    viewModel: FilterBuilderViewModel = hiltViewModel()
) {
    var filterRules by remember { mutableStateOf(parseExistingFilter(currentFilter)) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<FilterRule?>(null) }
    var currentTab by remember { mutableStateOf(FilterBuilderTab.MANUAL) }
    val generatedFilter by remember { derivedStateOf { generateFilterString(filterRules) } }

    val analysisState by viewModel.analysisState.collectAsState()
    val selectedItems by viewModel.selectedItems.collectAsState()

    // Analyze APK when file is provided and tab is switched to APK analysis
    LaunchedEffect(selectedApkFile, currentTab) {
        if (selectedApkFile != null && currentTab == FilterBuilderTab.APK_ANALYSIS) {
            viewModel.analyzeApk(selectedApkFile)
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
                                "Filter Builder",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${filterRules.size} rules configured",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = { showAddRuleDialog = true },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add Rule")
                        }
                    }

                    // Filter info
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Build APK Protection Filters",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Create whitelist and blacklist rules to protect specific methods, classes, or entire packages from obfuscation.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.2f
                        )

                        // Tab selector
                        TabRow(
                            selectedTabIndex = currentTab.ordinal,
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            FilterBuilderTab.values().forEach { tab ->
                                Tab(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    text = { Text(tab.displayName) },
                                    icon = { Icon(tab.icon, contentDescription = null) }
                                )
                            }
                        }
                    }
                }
            }

            // Content Section
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Tab content
                when (currentTab) {
                    FilterBuilderTab.MANUAL -> ManualRulesContent(
                        filterRules = filterRules,
                        onAddRule = { showAddRuleDialog = true },
                        onEditRule = { editingRule = it },
                        onDeleteRule = { rule ->
                            filterRules = filterRules.filter { it.id != rule.id }
                        }
                    )

                    FilterBuilderTab.APK_ANALYSIS -> ApkAnalysisContent(
                        analysisState = analysisState,
                        selectedItems = selectedItems,
                        selectedApkFile = selectedApkFile,
                        viewModel = viewModel
                    )
                }

                // Combined Generated Filter Preview
                val finalFilter = when (currentTab) {
                    FilterBuilderTab.MANUAL -> generatedFilter
                    FilterBuilderTab.APK_ANALYSIS -> {
                        val apkRules = viewModel.generateFilterRules()
                        generateFilterString(apkRules)
                    }
                }

                if (finalFilter.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "Generated Filter",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    finalFilter,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                // Save Button
                val canSave = when (currentTab) {
                    FilterBuilderTab.MANUAL -> filterRules.isNotEmpty()
                    FilterBuilderTab.APK_ANALYSIS -> selectedItems.isNotEmpty()
                }

                Button(
                    onClick = {
                        val filterToSave = when (currentTab) {
                            FilterBuilderTab.MANUAL -> generatedFilter
                            FilterBuilderTab.APK_ANALYSIS -> {
                                val apkRules = viewModel.generateFilterRules()
                                generateFilterString(apkRules)
                            }
                        }
                        onSaveFilter(filterToSave)
                        onNavigateBack()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    enabled = canSave
                ) {
                    Text("Save Filter Configuration")
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Add/Edit Rule Dialog
    if (showAddRuleDialog || editingRule != null) {
        FilterRuleDialog(
            rule = editingRule,
            onDismiss = {
                showAddRuleDialog = false
                editingRule = null
            },
            onSave = { rule ->
                if (editingRule != null) {
                    filterRules = filterRules.map { if (it.id == rule.id) rule else it }
                } else {
                    filterRules = filterRules + rule
                }
                showAddRuleDialog = false
                editingRule = null
            }
        )
    }
}

/**
 * Filter Rule Card
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterRuleCard(
    rule: FilterRule,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = when {
            rule.isBlacklist -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Rule type icon
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
            ) {
                Icon(
                    when (rule.ruleType) {
                        FilterRuleType.CLASS_METHOD -> Icons.Default.Call
                        FilterRuleType.ALL_CLASS_METHODS -> Icons.Default.Class
                        FilterRuleType.PACKAGE_ALL -> Icons.Default.Folder
                        FilterRuleType.METHOD_ALL_CLASSES -> Icons.Default.CallSplit
                    },
                    contentDescription = null,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp),
                    tint = when {
                        rule.isBlacklist -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            }

            // Rule details
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        rule.ruleType.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            rule.isBlacklist -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = when {
                            rule.isBlacklist -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }
                    ) {
                        Text(
                            if (rule.isBlacklist) "BLACKLIST" else "WHITELIST",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    generateRuleDescription(rule),
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        rule.isBlacklist -> MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                        else -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    }
                )
            }

            // Actions
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit",
                        modifier = Modifier.size(16.dp),
                        tint = when {
                            rule.isBlacklist -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        modifier = Modifier.size(16.dp),
                        tint = when {
                            rule.isBlacklist -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
            }
        }
    }
}

/**
 * Manual Rules Content
 */
@Composable
private fun ManualRulesContent(
    filterRules: List<FilterRule>,
    onAddRule: () -> Unit,
    onEditRule: (FilterRule) -> Unit,
    onDeleteRule: (FilterRule) -> Unit
) {
    // Rules List
    if (filterRules.isNotEmpty()) {
        Text(
            "Filter Rules",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.heightIn(max = 300.dp)
        ) {
            items(filterRules) { rule ->
                FilterRuleCard(
                    rule = rule,
                    onEdit = { onEditRule(rule) },
                    onDelete = { onDeleteRule(rule) }
                )
            }
        }
    } else {
        // Empty state
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    Icons.Outlined.FilterList,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "No Filter Rules",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Add rules to protect specific parts of your APK from obfuscation",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onAddRule,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text("Create First Rule")
                }
            }
        }
    }
}

/**
 * APK Analysis Content
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApkAnalysisContent(
    analysisState: FilterBuilderViewModel.AnalysisState,
    selectedItems: Set<String>,
    selectedApkFile: File?,
    viewModel: FilterBuilderViewModel
) {
    // Show APK contents in bottom sheet when analysis is successful
    var showApkContentsSheet by remember { mutableStateOf(false) }

    when (analysisState) {
        is FilterBuilderViewModel.AnalysisState.Idle -> {
            if (selectedApkFile == null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Android,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "No APK Selected",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Select an APK file in the main screen to analyze its contents",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Analytics,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Ready to Analyze",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "APK: ${selectedApkFile.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { viewModel.analyzeApk(selectedApkFile) }) {
                            Text("Start Analysis")
                        }
                    }
                }
            }
        }

        is FilterBuilderViewModel.AnalysisState.Analyzing -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        "Analyzing APK...",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Extracting classes and methods from DEX files",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        is FilterBuilderViewModel.AnalysisState.Success -> {
            val result = analysisState.result
            val (packageCount, classCount, methodCount) = viewModel.getSelectionCount()

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Summary
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${result.totalClasses}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Classes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${result.totalMethods}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Methods",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${result.packages.size}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Packages",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                // Selection summary
                if (selectedItems.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "$packageCount",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    "Packages Selected",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "$classCount",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    "Classes Selected",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "$methodCount",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    "Methods Selected",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }

                // Browse APK Contents Button
                Button(
                    onClick = { showApkContentsSheet = true },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Icon(
                        Icons.Default.List,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text("Browse APK Contents")
                }
            }
        }

        is FilterBuilderViewModel.AnalysisState.Error -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        Icons.Default.Error,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        "Analysis Failed",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        analysisState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                    if (selectedApkFile != null) {
                        Button(
                            onClick = { viewModel.analyzeApk(selectedApkFile) },
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            Text("Retry Analysis")
                        }
                    }
                }
            }
        }
    }

    // APK Contents Bottom Sheet
    if (showApkContentsSheet && analysisState is FilterBuilderViewModel.AnalysisState.Success) {
        ApkContentsBottomSheet(
            result = analysisState.result,
            selectedItems = selectedItems,
            viewModel = viewModel,
            onDismiss = { showApkContentsSheet = false }
        )
    }
}

/**
 * APK Contents Bottom Sheet with Hierarchical Structure
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApkContentsBottomSheet(
    result: ApkAnalysisResult,
    selectedItems: Set<String>,
    viewModel: FilterBuilderViewModel,
    onDismiss: () -> Unit
) {
    // Create hierarchical package tree
    val packageTree = createPackageTree(result.classes)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.9f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    Icons.Default.Android,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "APK Contents",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${result.totalClasses} classes • ${result.totalMethods} methods",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Hierarchical content
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Render package tree starting from root
                renderPackageTree(
                    nodes = packageTree.children,
                    selectedItems = selectedItems,
                    viewModel = viewModel,
                    indentLevel = 0
                )
            }
        }
    }
}

/**
 * Create a hierarchical tree structure from package names
 */
private fun createPackageTree(classes: List<ApkClassInfo>): PackageNode {
    val root = PackageNode("", "", mutableListOf(), mutableListOf())

    classes.forEach { classInfo ->
        if (classInfo.packageName.isNotBlank()) {
            val parts = classInfo.packageName.split(".")
            var currentNode = root

            parts.forEachIndexed { index, part ->
                val fullPath = parts.take(index + 1).joinToString(".")
                val existingNode = currentNode.children.find { it.name == part }

                if (existingNode != null) {
                    currentNode = existingNode
                } else {
                    val newNode = PackageNode(
                        name = part,
                        fullPath = fullPath,
                        children = mutableListOf(),
                        classes = mutableListOf()
                    )
                    currentNode.children.add(newNode)
                    currentNode = newNode
                }
            }

            // Add class to the final package node
            currentNode.classes.add(classInfo)
        } else {
            // Classes without package go to root
            root.classes.add(classInfo)
        }
    }

    // Sort children alphabetically
    fun sortNode(node: PackageNode) {
        node.children.sortBy { it.name }
        node.children.forEach { sortNode(it) }
    }
    sortNode(root)

    return root
}

/**
 * Package tree node data class
 */
data class PackageNode(
    val name: String,
    val fullPath: String,
    val children: MutableList<PackageNode>,
    val classes: MutableList<ApkClassInfo>
)

/**
 * Render package tree recursively
 */
private fun LazyListScope.renderPackageTree(
    nodes: List<PackageNode>,
    selectedItems: Set<String>,
    viewModel: FilterBuilderViewModel,
    indentLevel: Int
) {
    nodes.forEach { node ->
        item {
            PackageTreeItem(
                node = node,
                selectedItems = selectedItems,
                viewModel = viewModel,
                indentLevel = indentLevel
            )
        }
    }
}

/**
 * Package Tree Item - Hierarchical display
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PackageTreeItem(
    node: PackageNode,
    selectedItems: Set<String>,
    viewModel: FilterBuilderViewModel,
    indentLevel: Int = 0
) {
    var expanded by remember { mutableStateOf(false) }

    val hasChildren = node.children.isNotEmpty() || node.classes.isNotEmpty()
    val indentPadding = (indentLevel * 24).dp

    // Check if this package is directly selected
    val packageItemId = if (node.fullPath.isNotBlank()) "package:${node.fullPath}" else ""
    val isPackageSelected = packageItemId.isNotBlank() && selectedItems.contains(packageItemId)
    
    // Calculate selection stats for this subtree
    val allClassesInSubtree = getAllClassesInSubtree(node)
    val allMethodsInSubtree = allClassesInSubtree.flatMap { it.methods }

    val classItemIds = allClassesInSubtree.map { "class:${it.className}" }
    val selectedClassCount = classItemIds.count { selectedItems.contains(it) }

    // Create method item IDs by finding the class for each method
    val methodItemIds = allClassesInSubtree.flatMap { classInfo ->
        classInfo.methods.map { method -> "method:${classInfo.className}::${method.signature}" }
    }
    val selectedMethodCount = methodItemIds.count { selectedItems.contains(it) }

    val hasSelections = isPackageSelected || selectedClassCount > 0 || selectedMethodCount > 0
    val isFullySelected = isPackageSelected || (selectedClassCount == allClassesInSubtree.size &&
                         selectedMethodCount == allMethodsInSubtree.size)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentPadding),
        shape = MaterialTheme.shapes.medium,
        color = when {
            isFullySelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
            hasSelections -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
            else -> MaterialTheme.colorScheme.surfaceContainerLowest
        }
    ) {
        Column {
            // Package header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = hasChildren) { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Expand/collapse icon (only show if has children)
                if (hasChildren) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(modifier = Modifier.size(20.dp))
                }

                // Package checkbox
                TriStateCheckbox(
                    state = when {
                        isPackageSelected -> ToggleableState.On
                        hasSelections -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    },
                    onClick = {
                        // Toggle package selection
                        if (node.fullPath.isNotBlank()) {
                            viewModel.toggleItemSelection("package:${node.fullPath}")
                        } else {
                            // For root level, toggle all items in this subtree
                            toggleSubtreeSelection(node, viewModel, !isFullySelected)
                        }
                    }
                )

                // Package info
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            node.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    val statsText = buildString {
                        if (node.classes.isNotEmpty()) {
                            append("${node.classes.size} classes")
                        }
                        if (node.children.isNotEmpty()) {
                            if (isNotEmpty()) append(" • ")
                            append("${node.children.size} subpackages")
                        }
                        val totalMethods = node.classes.sumOf { it.methods.size }
                        if (totalMethods > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("$totalMethods methods")
                        }
                    }

                    if (statsText.isNotEmpty()) {
                        Text(
                            statsText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Selection indicators
                if (hasSelections) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isPackageSelected) {
                            Badge(
                                content = { Text("PACKAGE") },
                                containerColor = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        if (selectedClassCount > 0) {
                            Badge(
                                content = { Text("$selectedClassCount") },
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (selectedMethodCount > 0) {
                            Badge(
                                content = { Text("$selectedMethodCount") },
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Children (when expanded)
            AnimatedVisibility(visible = expanded) {
                Column {
                    // Sub-packages first
                    node.children.forEach { childNode ->
                        PackageTreeItem(
                            node = childNode,
                            selectedItems = selectedItems,
                            viewModel = viewModel,
                            indentLevel = indentLevel + 1
                        )
                    }

                    // Then classes in this package
                    node.classes.sortedBy { it.simpleName }.forEach { classInfo ->
                        ClassTreeItem(
                            classInfo = classInfo,
                            selectedItems = selectedItems,
                            viewModel = viewModel,
                            indentLevel = indentLevel + 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Get all classes in a package subtree recursively
 */
private fun getAllClassesInSubtree(node: PackageNode): List<ApkClassInfo> {
    val classes = mutableListOf<ApkClassInfo>()
    classes.addAll(node.classes)
    node.children.forEach { child ->
        classes.addAll(getAllClassesInSubtree(child))
    }
    return classes
}

/**
 * Toggle selection for entire subtree
 */
private fun toggleSubtreeSelection(node: PackageNode, viewModel: FilterBuilderViewModel, select: Boolean) {
    // For package selection, use package-level selection instead of individual classes/methods
    if (node.fullPath.isNotBlank()) {
        val packageItemId = "package:${node.fullPath}"
        if (select) {
            viewModel.toggleItemSelection(packageItemId)
        } else {
            viewModel.toggleItemSelection(packageItemId)
        }
    } else {
        // For root level, toggle individual classes
        node.classes.forEach { classInfo ->
            if (select) {
                viewModel.toggleItemSelection("class:${classInfo.className}")
                // Also select all methods in the class
                classInfo.methods.forEach { method ->
                    viewModel.toggleItemSelection("method:${classInfo.className}::${method.signature}")
                }
            } else {
                viewModel.toggleItemSelection("class:${classInfo.className}")
                classInfo.methods.forEach { method ->
                    viewModel.toggleItemSelection("method:${classInfo.className}::${method.signature}")
                }
            }
        }
    }

    // Recursively toggle children
    node.children.forEach { child ->
        toggleSubtreeSelection(child, viewModel, select)
    }
}

/**
 * Class Tree Item - Shows under packages
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassTreeItem(
    classInfo: ApkClassInfo,
    selectedItems: Set<String>,
    viewModel: FilterBuilderViewModel,
    indentLevel: Int = 0
) {
    var expanded by remember { mutableStateOf(false) }

    val classItemId = "class:${classInfo.className}"
    val isClassSelected = selectedItems.contains(classItemId)

    val methodItemIds = classInfo.methods.map { "method:${classInfo.className}::${it.signature}" }
    val selectedMethodCount = methodItemIds.count { selectedItems.contains(it) }
    val hasMethodSelections = selectedMethodCount > 0

    val indentPadding = (indentLevel * 24).dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentPadding),
        shape = MaterialTheme.shapes.small,
        color = when {
            isClassSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
            hasMethodSelections -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.2f)
            else -> Color.Transparent
        }
    ) {
        Column {
            // Class header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Class checkbox
                Checkbox(
                    checked = isClassSelected,
                    onCheckedChange = { viewModel.toggleItemSelection(classItemId) }
                )

                // Class icon and name
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Class,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        classInfo.simpleName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Method count and selection badge
                Text(
                    "${classInfo.methods.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (selectedMethodCount > 0) {
                    Badge(
                        content = { Text("$selectedMethodCount") },
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                }

                // Expand/collapse
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Methods (when expanded)
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 36.dp)) {
                    classInfo.methods.sortedBy { it.name }.forEach { method ->
                        MethodTreeItem(
                            className = classInfo.className,
                            method = method,
                            selectedItems = selectedItems,
                            viewModel = viewModel,
                            indentLevel = indentLevel + 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Method Tree Item - Shows under classes
 */
@Composable
private fun MethodTreeItem(
    className: String,
    method: com.musk.dex2c.data.repository.ApkMethodInfo,
    selectedItems: Set<String>,
    viewModel: FilterBuilderViewModel,
    indentLevel: Int = 0
) {
    val methodItemId = "method:$className::${method.signature}"
    val isSelected = selectedItems.contains(methodItemId)

    val indentPadding = (indentLevel * 24).dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentPadding, top = 4.dp, bottom = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Checkbox(
            checked = isSelected,
            onCheckedChange = { viewModel.toggleItemSelection(methodItemId) }
        )

        // Method icon
        Icon(
            if (method.isConstructor) Icons.Default.Build else Icons.Default.Call,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = if (method.isConstructor) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
        )

        Text(
            method.signature,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Filter Rule Creation/Edit Modal Bottom Sheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterRuleDialog(
    rule: FilterRule? = null,
    onDismiss: () -> Unit,
    onSave: (FilterRule) -> Unit
) {
    var ruleType by remember { mutableStateOf(rule?.ruleType ?: FilterRuleType.CLASS_METHOD) }
    var packageName by remember { mutableStateOf(rule?.packageName ?: "") }
    var className by remember { mutableStateOf(rule?.className ?: "") }
    var methodName by remember { mutableStateOf(rule?.methodName ?: "") }
    var isBlacklist by remember { mutableStateOf(rule?.isBlacklist ?: false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.9f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Title
            Text(
                if (rule == null) "Add Filter Rule" else "Edit Filter Rule",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            // Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Rule Type Selection
                Text("Rule Type", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterRuleType.values().forEach { type ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(
                                selected = ruleType == type,
                                onClick = { ruleType = type }
                            )
                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                Text(
                                    type.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    type.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Package Input
                OutlinedTextField(
                    value = packageName,
                    onValueChange = { packageName = it },
                    label = { Text("Package Name") },
                    placeholder = { Text("com.example.app") },
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("e.g., com/example/app") }
                )

                // Class Input (for specific rules)
                if (ruleType == FilterRuleType.CLASS_METHOD || ruleType == FilterRuleType.ALL_CLASS_METHODS) {
                    OutlinedTextField(
                        value = className,
                        onValueChange = { className = it },
                        label = { Text("Class Name") },
                        placeholder = { Text("MainActivity") },
                        modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Simple class name without package") }
                    )
                }

                // Method Input (for specific method rules)
                if (ruleType == FilterRuleType.CLASS_METHOD || ruleType == FilterRuleType.METHOD_ALL_CLASSES) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = methodName,
                            onValueChange = { methodName = it },
                            label = { Text("Method Name") },
                            placeholder = { Text("onCreate") },
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = { Text("Method name with parentheses, e.g., onCreate()") }
                        )

                        // Common methods suggestions
                        Text(
                            "Common Android Methods:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            commonAndroidMethods.forEach { method ->
                                AssistChip(
                                    onClick = { methodName = "$method(" },
                                    label = { Text(method) }
                                )
                            }
                        }
                    }
                }

                // Blacklist/Whitelist Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Rule Type:",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !isBlacklist,
                        onClick = { isBlacklist = false },
                        label = { Text("Whitelist") },
                        leadingIcon = if (!isBlacklist) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilterChip(
                        selected = isBlacklist,
                        onClick = { isBlacklist = true },
                        label = { Text("Blacklist") },
                        leadingIcon = if (isBlacklist) {
                            { Icon(Icons.Default.Close, contentDescription = null) }
                        } else null
                    )
                }

                // Preview
                val previewRule = FilterRule(
                    packageName = packageName,
                    className = className,
                    methodName = methodName,
                    isBlacklist = isBlacklist,
                    ruleType = ruleType
                )
                val previewText = generateRuleString(previewRule)

                if (previewText.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            previewText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val newRule = FilterRule(
                            id = rule?.id ?: java.util.UUID.randomUUID().toString(),
                            packageName = packageName.trim(),
                            className = className.trim(),
                            methodName = methodName.trim(),
                            isBlacklist = isBlacklist,
                            ruleType = ruleType
                        )
                        onSave(newRule)
                    },
                    modifier = Modifier.weight(1f),
                    enabled = when (ruleType) {
                        FilterRuleType.CLASS_METHOD -> packageName.isNotBlank() && className.isNotBlank() && methodName.isNotBlank()
                        FilterRuleType.ALL_CLASS_METHODS -> packageName.isNotBlank() && className.isNotBlank()
                        FilterRuleType.PACKAGE_ALL -> packageName.isNotBlank()
                        FilterRuleType.METHOD_ALL_CLASSES -> methodName.isNotBlank()
                    }
                ) {
                    Text(if (rule == null) "Add Rule" else "Save Changes")
                }
            }
        }
    }
}

/**
 * Generate rule description for display
 */
private fun generateRuleDescription(rule: FilterRule): String {
    return when (rule.ruleType) {
        FilterRuleType.CLASS_METHOD ->
            "${rule.packageName}/${rule.className};${rule.methodName}"
        FilterRuleType.ALL_CLASS_METHODS ->
            "${rule.packageName}/${rule.className};.*"
        FilterRuleType.PACKAGE_ALL ->
            "${rule.packageName}/.*;.*"
        FilterRuleType.METHOD_ALL_CLASSES ->
            ".*;${rule.methodName}"
    }
}

/**
 * Generate filter string from rule
 */
private fun generateRuleString(rule: FilterRule): String {
    val ruleString = generateRuleDescription(rule)
    return if (rule.isBlacklist) "!$ruleString" else ruleString
}

/**
 * Generate complete filter string from all rules
 */
private fun generateFilterString(rules: List<FilterRule>): String {
    return rules.joinToString("\n") { generateRuleString(it) }
}

/**
 * Parse existing filter string into rules (basic implementation)
 */
private fun parseExistingFilter(filterString: String): List<FilterRule> {
    if (filterString.isBlank()) return emptyList()

    return filterString.lines()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            try {
                val isBlacklist = line.startsWith("!")
                val cleanLine = line.removePrefix("!")

                // Basic parsing - this is simplified
                // In a real implementation, you'd want more sophisticated parsing
                val parts = cleanLine.split(";")
                if (parts.size == 2) {
                    val classPart = parts[0]
                    val methodPart = parts[1]

                    val classParts = classPart.split("/")
                    val packageName = classParts.dropLast(1).joinToString("/")
                    val className = classParts.last()

                    FilterRule(
                        packageName = packageName,
                        className = if (className == ".*") "" else className,
                        methodName = if (methodPart == ".*") "" else methodPart,
                        isBlacklist = isBlacklist,
                        ruleType = when {
                            className == ".*" && methodPart == ".*" -> FilterRuleType.PACKAGE_ALL
                            methodPart == ".*" -> FilterRuleType.ALL_CLASS_METHODS
                            classPart == ".*" -> FilterRuleType.METHOD_ALL_CLASSES
                            else -> FilterRuleType.CLASS_METHOD
                        }
                    )
                } else null
            } catch (e: Exception) {
                null // Skip invalid lines
            }
        }
}
