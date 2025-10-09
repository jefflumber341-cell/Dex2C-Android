package com.musk.dex2c.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musk.dex2c.data.repository.ApkAnalysisResult
import com.musk.dex2c.data.repository.ApkAnalyzerRepository
import com.musk.dex2c.data.repository.ApkClassInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * ViewModel for the Filter Builder screen
 */
@HiltViewModel
class FilterBuilderViewModel @Inject constructor(
    private val apkAnalyzerRepository: ApkAnalyzerRepository
) : ViewModel() {

    private val _analysisState = MutableStateFlow<AnalysisState>(AnalysisState.Idle)
    val analysisState: StateFlow<AnalysisState> = _analysisState

    private val _selectedItems = MutableStateFlow<Set<String>>(emptySet())
    val selectedItems: StateFlow<Set<String>> = _selectedItems

    private var currentApkFile: File? = null
    private var currentAnalysisResult: ApkAnalysisResult? = null

    /**
     * Analysis states
     */
    sealed class AnalysisState {
        data object Idle : AnalysisState()
        data object Analyzing : AnalysisState()
        data class Success(val result: ApkAnalysisResult) : AnalysisState()
        data class Error(val message: String) : AnalysisState()
    }

    /**
     * Analyzes the selected APK file
     */
    fun analyzeApk(apkFile: File) {
        if (_analysisState.value is AnalysisState.Analyzing) return

        currentApkFile = apkFile
        _analysisState.value = AnalysisState.Analyzing
        _selectedItems.value = emptySet()

        viewModelScope.launch {
            apkAnalyzerRepository.analyzeApk(apkFile)
                .onSuccess { result ->
                    currentAnalysisResult = result
                    _analysisState.value = AnalysisState.Success(result)
                }
                .onFailure { error ->
                    _analysisState.value = AnalysisState.Error(error.message ?: "Failed to analyze APK")
                }
        }
    }

    /**
     * Toggles selection of an item (class, method, or package)
     */
    fun toggleItemSelection(itemId: String) {
        val currentSelection = _selectedItems.value
        _selectedItems.value = if (currentSelection.contains(itemId)) {
            currentSelection - itemId
        } else {
            currentSelection + itemId
        }
    }

    /**
     * Selects all items in a category
     */
    fun selectAllInCategory(category: String, items: List<String>) {
        val itemIds = items.map { "$category:$it" }
        _selectedItems.value = _selectedItems.value + itemIds
    }

    /**
     * Deselects all items in a category
     */
    fun deselectAllInCategory(category: String, items: List<String>) {
        val itemIds = items.map { "$category:$it" }
        _selectedItems.value = _selectedItems.value - itemIds
    }

    /**
     * Generates filter rules based on current selections
     * 
     * This method creates the proper wildcard patterns as specified in the Dex2C documentation:
     * - Package selection: "com/package/.*;.*" (protects all classes and methods in package)
     * - Class selection: "com/package/Class;.*" (protects all methods in class)
     * - Method selection: "com/package/Class;method()" (protects specific method)
     */
    fun generateFilterRules(isBlacklist: Boolean = false): List<FilterRule> {
        val result = currentAnalysisResult ?: return emptyList()
        val selectedItems = _selectedItems.value
        val rules = mutableListOf<FilterRule>()

        // Generate package rules - use wildcard pattern for entire package
        selectedItems.filter { it.startsWith("package:") }
            .forEach { itemId ->
                val packageName = itemId.removePrefix("package:")
                rules.add(FilterRule(
                    packageName = packageName,
                    className = "",
                    methodName = "",
                    isBlacklist = isBlacklist,
                    ruleType = FilterRuleType.PACKAGE_ALL
                ))
            }

        // Generate class rules - use wildcard pattern for all methods in class
        selectedItems.filter { it.startsWith("class:") }
            .forEach { itemId ->
                val className = itemId.removePrefix("class:")
                val classInfo = result.classes.find { it.className == className }
                if (classInfo != null) {
                    rules.add(FilterRule(
                        packageName = classInfo.packageName,
                        className = classInfo.simpleName,
                        methodName = "",
                        isBlacklist = isBlacklist,
                        ruleType = FilterRuleType.ALL_CLASS_METHODS
                    ))
                }
            }

        // Generate method rules - only for individually selected methods
        selectedItems.filter { it.startsWith("method:") }
            .forEach { itemId ->
                val methodId = itemId.removePrefix("method:")
                val parts = methodId.split("::", limit = 2)
                if (parts.size == 2) {
                    val className = parts[0]
                    val methodSignature = parts[1]
                    val classInfo = result.classes.find { it.className == className }
                    if (classInfo != null) {
                        val methodInfo = classInfo.methods.find { it.signature == methodSignature }
                        if (methodInfo != null) {
                            rules.add(FilterRule(
                                packageName = classInfo.packageName,
                                className = classInfo.simpleName,
                                methodName = methodSignature,
                                isBlacklist = isBlacklist,
                                ruleType = FilterRuleType.CLASS_METHOD
                            ))
                        }
                    }
                }
            }

        return rules
    }

    /**
     * Gets the count of selected items by category
     */
    fun getSelectionCount(): Triple<Int, Int, Int> {
        val selectedItems = _selectedItems.value
        val packages = selectedItems.count { it.startsWith("package:") }
        val classes = selectedItems.count { it.startsWith("class:") }
        val methods = selectedItems.count { it.startsWith("method:") }
        return Triple(packages, classes, methods)
    }

    /**
     * Checks if all items in a category are selected
     */
    fun isCategoryFullySelected(category: String, items: List<String>): Boolean {
        val itemIds = items.map { "$category:$it" }
        return _selectedItems.value.containsAll(itemIds)
    }

    /**
     * Checks if any item in a category is selected
     */
    fun isCategoryPartiallySelected(category: String, items: List<String>): Boolean {
        val itemIds = items.map { "$category:$it" }
        return itemIds.any { _selectedItems.value.contains(it) }
    }

    /**
     * Resets the analysis state
     */
    fun reset() {
        _analysisState.value = AnalysisState.Idle
        _selectedItems.value = emptySet()
        currentApkFile = null
        currentAnalysisResult = null
    }
}

// Re-export FilterRule and FilterRuleType from the screen for convenience
typealias FilterRule = com.musk.dex2c.ui.screens.FilterRule
typealias FilterRuleType = com.musk.dex2c.ui.screens.FilterRuleType
