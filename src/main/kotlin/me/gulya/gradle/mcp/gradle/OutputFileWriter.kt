package me.gulya.gradle.mcp.gradle

import org.slf4j.LoggerFactory
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Preview of output that may have been written to files.
 *
 * @property stdoutPreview Preview of stdout (full content or first/last lines)
 * @property stderrPreview Preview of stderr (full content or first/last lines)
 * @property stdoutFilePath Absolute path to stdout file if written
 * @property stderrFilePath Absolute path to stderr file if written
 * @property stdoutLineCount Total number of lines in stdout
 * @property stderrLineCount Total number of lines in stderr
 * @property wasWrittenToFile True if output was written to files due to exceeding threshold
 */
data class OutputPreview(
    val stdoutPreview: String?,
    val stderrPreview: String?,
    val stdoutFilePath: String?,
    val stderrFilePath: String?,
    val stdoutLineCount: Int,
    val stderrLineCount: Int,
    val wasWrittenToFile: Boolean
)

/**
 * Utility for writing large Gradle task outputs to files.
 *
 * When task output exceeds a threshold, this utility writes the full output to files
 * in the Gradle build directory and returns a preview for the MCP response.
 */
object OutputFileWriter {
    private val log = LoggerFactory.getLogger(OutputFileWriter::class.java)

    private const val OUTPUT_LINE_THRESHOLD = 500
    private const val PREVIEW_HEAD_LINES = 50
    private const val PREVIEW_TAIL_LINES = 50
    private const val OUTPUT_DIR_NAME = "gradle-mcp-server"

    /**
     * Writes large outputs to files if they exceed the threshold.
     *
     * @param projectPath Absolute path to the Gradle project
     * @param buildDirectory Build directory from GradleProject model, or null to use fallback
     * @param tasks List of task names that were executed
     * @param stdoutContent Full stdout content
     * @param stderrContent Full stderr content
     * @return OutputPreview containing preview text and file paths if written
     */
    fun writeOutputsIfNeeded(
        projectPath: String,
        buildDirectory: File?,
        tasks: List<String>,
        stdoutContent: String,
        stderrContent: String
    ): OutputPreview {
        val stdoutLines = stdoutContent.lines()
        val stderrLines = stderrContent.lines()

        val stdoutLineCount = stdoutLines.size
        val stderrLineCount = stderrLines.size

        val shouldWriteStdout = stdoutLineCount > OUTPUT_LINE_THRESHOLD
        val shouldWriteStderr = stderrLineCount > OUTPUT_LINE_THRESHOLD

        // If neither exceeds threshold, return full content
        if (!shouldWriteStdout && !shouldWriteStderr) {
            return fullOutputPreview(stdoutContent, stderrContent, stdoutLineCount, stderrLineCount)
        }

        // Determine output directory
        val outputDir = determineOutputDirectory(projectPath, buildDirectory)

        // Create output directory
        try {
            outputDir.mkdirs()
        } catch (e: Exception) {
            log.warn("Failed to create output directory: {}", outputDir.absolutePath, e)
            return fullOutputPreview(stdoutContent, stderrContent, stdoutLineCount, stderrLineCount)
        }

        // Generate filenames
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val tasksSanitized = tasks.joinToString("-") { it.replace(":", "").replace(" ", "-") }
        val baseFilename = "gradle-mcp-$timestamp-$tasksSanitized"

        // Write files
        val stdoutFilePath = if (shouldWriteStdout) {
            writeToFile(outputDir, "$baseFilename-stdout.txt", stdoutContent)
        } else null

        val stderrFilePath = if (shouldWriteStderr) {
            writeToFile(outputDir, "$baseFilename-stderr.txt", stderrContent)
        } else null

        // If file writing failed, fallback to full output
        if ((shouldWriteStdout && stdoutFilePath == null) || (shouldWriteStderr && stderrFilePath == null)) {
            log.warn("File writing failed for some outputs, returning full content in response")
            return fullOutputPreview(stdoutContent, stderrContent, stdoutLineCount, stderrLineCount)
        }

        // Generate previews
        val stdoutPreview = if (shouldWriteStdout) {
            generatePreview(stdoutLines, PREVIEW_HEAD_LINES, PREVIEW_TAIL_LINES)
        } else {
            stdoutContent
        }

        val stderrPreview = if (shouldWriteStderr) {
            generatePreview(stderrLines, PREVIEW_HEAD_LINES, PREVIEW_TAIL_LINES)
        } else {
            stderrContent
        }

        return OutputPreview(
            stdoutPreview = stdoutPreview,
            stderrPreview = stderrPreview,
            stdoutFilePath = stdoutFilePath,
            stderrFilePath = stderrFilePath,
            stdoutLineCount = stdoutLineCount,
            stderrLineCount = stderrLineCount,
            wasWrittenToFile = true
        )
    }

    /**
     * Determines the output directory for writing files.
     * Uses the build directory if available, otherwise falls back to <projectPath>/build.
     */
    private fun determineOutputDirectory(projectPath: String, buildDirectory: File?): File {
        val baseDir = buildDirectory ?: File(projectPath, "build")
        return File(baseDir, "tmp/$OUTPUT_DIR_NAME")
    }

    /**
     * Writes content to a file and returns the absolute path, or null if writing fails.
     */
    private fun writeToFile(directory: File, filename: String, content: String): String? {
        return try {
            val file = File(directory, filename)
            file.writeText(content)
            log.info("Wrote output to file: {}", file.absolutePath)
            file.absolutePath
        } catch (e: Exception) {
            log.warn("Failed to write file: {}", filename, e)
            null
        }
    }

    /**
     * Generates a preview showing first N and last N lines with a truncation marker.
     */
    private fun generatePreview(lines: List<String>, headLines: Int, tailLines: Int): String {
        if (lines.size <= headLines + tailLines) {
            return lines.joinToString("\n")
        }

        val head = lines.take(headLines)
        val tail = lines.takeLast(tailLines)
        val truncatedCount = lines.size - headLines - tailLines

        return buildString {
            appendLine(head.joinToString("\n"))
            appendLine()
            appendLine("... [Output truncated - $truncatedCount lines written to file] ...")
            appendLine()
            append(tail.joinToString("\n"))
        }
    }

    /**
     * Creates an OutputPreview with full content inline (not written to files).
     * Used when output is below threshold or when file writing fails.
     */
    private fun fullOutputPreview(
        stdoutContent: String,
        stderrContent: String,
        stdoutLineCount: Int,
        stderrLineCount: Int
    ): OutputPreview = OutputPreview(
        stdoutPreview = stdoutContent,
        stderrPreview = stderrContent,
        stdoutFilePath = null,
        stderrFilePath = null,
        stdoutLineCount = stdoutLineCount,
        stderrLineCount = stderrLineCount,
        wasWrittenToFile = false
    )
}
