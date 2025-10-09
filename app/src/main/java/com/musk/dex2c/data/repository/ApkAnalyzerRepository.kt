package com.musk.dex2c.data.repository

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jf.dexlib2.DexFileFactory
import org.jf.dexlib2.Opcodes
import org.jf.dexlib2.dexbacked.DexBackedDexFile
import org.jf.dexlib2.iface.ClassDef
import org.jf.dexlib2.iface.Method
import java.io.File
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for analyzing APK files to extract class and method information
 */
@Singleton
class ApkAnalyzerRepository @Inject constructor() {

    companion object {
        private const val TAG = "ApkAnalyzerRepository"
    }

    /**
     * Analyzes an APK file and extracts class/method/package information
     */
    suspend fun analyzeApk(apkFile: File): Result<ApkAnalysisResult> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Starting APK analysis for: ${apkFile.absolutePath}")

            val dexFiles = extractDexFiles(apkFile)
            if (dexFiles.isEmpty()) {
                return@withContext Result.failure(Exception("No DEX files found in APK"))
            }

            val classes = mutableListOf<ApkClassInfo>()
            val packages = mutableSetOf<String>()

            dexFiles.forEach { dexFile ->
                try {
                    val dex = DexFileFactory.loadDexFile(dexFile, Opcodes.getDefault())
                    if (dex is DexBackedDexFile) {
                        processDexFile(dex, classes, packages)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to process DEX file: ${dexFile.absolutePath}", e)
                } finally {
                    dexFile.delete() // Clean up temporary DEX file
                }
            }

            val result = ApkAnalysisResult(
                totalClasses = classes.size,
                totalMethods = classes.sumOf { it.methods.size },
                packages = packages.sorted(),
                classes = classes.sortedBy { it.className }
            )

            Log.d(TAG, "APK analysis completed: ${result.totalClasses} classes, ${result.totalMethods} methods, ${result.packages.size} packages")
            Result.success(result)

        } catch (e: Exception) {
            Log.e(TAG, "Failed to analyze APK", e)
            Result.failure(e)
        }
    }

    /**
     * Extracts DEX files from APK (ZIP archive)
     */
    private fun extractDexFiles(apkFile: File): List<File> {
        val dexFiles = mutableListOf<File>()
        val tempDir = File(apkFile.parentFile, "dex_temp_${System.currentTimeMillis()}")

        try {
            tempDir.mkdirs()
            ZipFile(apkFile).use { zipFile ->
                zipFile.entries().asSequence()
                    .filter { it.name.startsWith("classes") && it.name.endsWith(".dex") }
                    .forEach { entry ->
                        val dexFile = File(tempDir, entry.name)
                        zipFile.getInputStream(entry).use { input ->
                            dexFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        dexFiles.add(dexFile)
                    }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract DEX files", e)
            // Clean up any extracted files on error
            dexFiles.forEach { it.delete() }
            dexFiles.clear()
        }

        return dexFiles
    }

    /**
     * Processes a DEX file to extract class and method information
     */
    private fun processDexFile(
        dexFile: DexBackedDexFile,
        classes: MutableList<ApkClassInfo>,
        packages: MutableSet<String>
    ) {
        dexFile.classes.forEach { classDef ->
            try {
                val className = classDef.type
                // Convert DEX type descriptor to Java class name
                val javaClassName = typeDescriptorToJavaName(className)
                val packageName = extractPackageName(javaClassName)

                if (packageName.isNotBlank()) {
                    packages.add(packageName)
                }

                val methods = classDef.methods.map { method ->
                    val methodName = method.name
                    val parameters = method.parameters.joinToString("") { paramType ->
                        typeDescriptorToJavaName(paramType.toString())
                    }
                    val returnType = typeDescriptorToJavaName(method.returnType)

                    ApkMethodInfo(
                        name = methodName,
                        signature = "$methodName($parameters)$returnType",
                        isConstructor = methodName == "<init>" || methodName == "<clinit>"
                    )
                }

                classes.add(ApkClassInfo(
                    className = javaClassName,
                    packageName = packageName,
                    simpleName = extractSimpleClassName(javaClassName),
                    methods = methods
                ))

            } catch (e: Exception) {
                Log.w(TAG, "Failed to process class: ${classDef.type}", e)
            }
        }
    }

    /**
     * Converts DEX type descriptor to Java class name
     * Examples:
     * - "Ljava/lang/String;" -> "java.lang.String"
     * - "I" -> "int"
     * - "[I" -> "int[]"
     */
    private fun typeDescriptorToJavaName(descriptor: String): String {
        return when {
            descriptor.startsWith("L") && descriptor.endsWith(";") -> {
                // Object type: Ljava/lang/String; -> java.lang.String
                descriptor.substring(1, descriptor.length - 1).replace('/', '.')
            }
            descriptor.startsWith("[") -> {
                // Array type: [I -> int[]
                "${typeDescriptorToJavaName(descriptor.substring(1))}[]"
            }
            else -> {
                // Primitive types
                when (descriptor) {
                    "V" -> "void"
                    "Z" -> "boolean"
                    "B" -> "byte"
                    "S" -> "short"
                    "C" -> "char"
                    "I" -> "int"
                    "J" -> "long"
                    "F" -> "float"
                    "D" -> "double"
                    else -> descriptor
                }
            }
        }
    }

    /**
     * Extracts package name from fully qualified class name
     */
    private fun extractPackageName(className: String): String {
        val lastDotIndex = className.lastIndexOf('.')
        return if (lastDotIndex > 0) {
            className.substring(0, lastDotIndex)
        } else {
            "" // No package (default package)
        }
    }

    /**
     * Extracts simple class name from fully qualified class name
     */
    private fun extractSimpleClassName(className: String): String {
        val lastDotIndex = className.lastIndexOf('.')
        return if (lastDotIndex >= 0) {
            className.substring(lastDotIndex + 1)
        } else {
            className
        }
    }
}

/**
 * Result of APK analysis
 */
data class ApkAnalysisResult(
    val totalClasses: Int,
    val totalMethods: Int,
    val packages: List<String>,
    val classes: List<ApkClassInfo>
)

/**
 * Information about a class in the APK
 */
data class ApkClassInfo(
    val className: String,      // Full class name (e.g., "com.example.MainActivity")
    val packageName: String,    // Package name (e.g., "com.example")
    val simpleName: String,     // Simple class name (e.g., "MainActivity")
    val methods: List<ApkMethodInfo>
)

/**
 * Information about a method in a class
 */
data class ApkMethodInfo(
    val name: String,
    val signature: String,      // Full method signature
    val isConstructor: Boolean
)
