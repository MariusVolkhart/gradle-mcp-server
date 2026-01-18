package me.gulya.gradle.mcp.gradle

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import strikt.api.expectThat
import strikt.assertions.*
import java.io.File

class OutputFileWriterTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `should return full output inline when below threshold`() {
        // Generate 400 lines of output (below 500-line threshold)
        val stdout = (1..400).joinToString("\n") { "stdout line $it" }
        val stderr = ""
        val projectPath = tempDir.absolutePath

        val result = OutputFileWriter.writeOutputsIfNeeded(
            projectPath = projectPath,
            buildDirectory = null,
            tasks = listOf("build"),
            stdoutContent = stdout,
            stderrContent = stderr
        )

        // Verify output was NOT written to files
        expectThat(result.wasWrittenToFile).describedAs("Should not write to file when below threshold")
            .isFalse()
        expectThat(result.stdoutFilePath).describedAs("Should not have file path")
            .isNull()
        expectThat(result.stderrFilePath).describedAs("Should not have file path")
            .isNull()

        // Verify full output is returned inline
        expectThat(result.stdoutPreview).describedAs("Should return full stdout")
            .isEqualTo(stdout)
        expectThat(result.stderrPreview).describedAs("Should return full stderr")
            .isEqualTo(stderr)

        // Verify line counts are correct
        expectThat(result.stdoutLineCount).isEqualTo(400)
        // Note: "".lines() returns 1 line (the empty string), not 0
        expectThat(result.stderrLineCount).isEqualTo(1)
    }

    @Test
    fun `should write files when stdout exceeds threshold`() {
        // Generate 600 lines of output (exceeds 500-line threshold)
        val stdout = (1..600).joinToString("\n") { "stdout line $it" }
        val stderr = ""
        val buildDir = File(tempDir, "build")
        buildDir.mkdirs()
        val projectPath = tempDir.absolutePath

        val result = OutputFileWriter.writeOutputsIfNeeded(
            projectPath = projectPath,
            buildDirectory = buildDir,
            tasks = listOf("build"),
            stdoutContent = stdout,
            stderrContent = stderr
        )

        // Verify files were written
        expectThat(result.wasWrittenToFile).describedAs("Should write to file when exceeding threshold")
            .isTrue()
        expectThat(result.stdoutFilePath).describedAs("Should have stdout file path")
            .isNotNull()
        expectThat(result.stderrFilePath).describedAs("Stderr below threshold, should not have file")
            .isNull()

        // Verify line counts
        expectThat(result.stdoutLineCount).isEqualTo(600)
        // Note: "".lines() returns 1 line (the empty string), not 0
        expectThat(result.stderrLineCount).isEqualTo(1)

        // Verify file exists and contains full content
        val stdoutFile = File(result.stdoutFilePath!!)
        expectThat(stdoutFile.exists()).describedAs("Stdout file should exist")
            .isTrue()

        val fileLines = stdoutFile.readLines()
        expectThat(fileLines.size).describedAs("File should contain all 600 lines")
            .isEqualTo(600)
        expectThat(fileLines.first()).isEqualTo("stdout line 1")
        expectThat(fileLines.last()).isEqualTo("stdout line 600")

        // Verify preview format (first 50 + truncation marker + last 50)
        val previewLines = result.stdoutPreview!!.lines()
        expectThat(previewLines.first()).describedAs("Preview should start with first line")
            .isEqualTo("stdout line 1")
        expectThat(previewLines.last()).describedAs("Preview should end with last line")
            .isEqualTo("stdout line 600")

        // Verify truncation marker is present
        expectThat(result.stdoutPreview).describedAs("Preview should contain truncation marker")
            .contains("Output truncated")
            .contains("lines written to file")

        // Verify preview is shorter than full output
        expectThat(previewLines.size).describedAs("Preview should be truncated")
            .isLessThan(600)
    }

    @Test
    fun `should use fallback directory when build directory is null`() {
        // Generate 600 lines to trigger file writing
        val stdout = (1..600).joinToString("\n") { "line $it" }
        val stderr = ""
        val projectPath = tempDir.absolutePath

        val result = OutputFileWriter.writeOutputsIfNeeded(
            projectPath = projectPath,
            buildDirectory = null,  // No build directory provided
            tasks = listOf("build"),
            stdoutContent = stdout,
            stderrContent = stderr
        )

        // Verify files were written
        expectThat(result.wasWrittenToFile).describedAs("Should write to file")
            .isTrue()
        expectThat(result.stdoutFilePath).describedAs("Should have stdout file path")
            .isNotNull()

        // Verify file is in fallback location: <projectPath>/build/tmp/gradle-mcp-server/
        val expectedDirPath = "$projectPath/build/tmp/gradle-mcp-server"
        expectThat(result.stdoutFilePath!!).describedAs("Should use fallback directory")
            .startsWith(expectedDirPath)

        // Verify fallback directory was created
        val fallbackDir = File(expectedDirPath)
        expectThat(fallbackDir.exists()).describedAs("Fallback directory should exist")
            .isTrue()
        expectThat(fallbackDir.isDirectory).describedAs("Fallback path should be a directory")
            .isTrue()

        // Verify file exists and has correct content
        val stdoutFile = File(result.stdoutFilePath)
        expectThat(stdoutFile.exists()).describedAs("Output file should exist")
            .isTrue()
        expectThat(stdoutFile.readLines().size).describedAs("File should contain all lines")
            .isEqualTo(600)
    }
}
