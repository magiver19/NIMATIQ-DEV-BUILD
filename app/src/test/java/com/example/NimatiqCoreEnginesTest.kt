package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EnvironmentSettings
import com.example.domain.model.ProjectType
import com.example.engine.KeystoreCryptoEngine
import com.example.engine.ProjectWorkspaceManager
import com.example.engine.ShellExecutionEngine
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NimatiqCoreEnginesTest {

    @Test
    fun `create and analyze Kotlin Android project scaffold`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ProjectWorkspaceManager(context)

        val project = manager.createScaffoldProject(
            name = "TestApp",
            packageName = "com.nimatiq.testapp",
            projectType = ProjectType.KOTLIN_ANDROID,
            compileSdk = "35",
            minSdk = "24"
        )
        val analysis = manager.analyzeProjectDirectory(project.id, project.name, File(project.path))

        assertEquals(ProjectType.KOTLIN_ANDROID, analysis.projectType)
        assertEquals("com.nimatiq.testapp", analysis.packageName)
        assertEquals("8.11.1", analysis.gradleVersion)
        assertEquals("8.7.3", analysis.agpVersion)
        assertEquals("35", analysis.compileSdk)
    }

    @Test
    fun `create and inspect PKCS12 keystore with X509 certificate`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = KeystoreCryptoEngine(context)

        val (file, result) = engine.createPkcs12Keystore(
            fileName = "unit_test_${System.currentTimeMillis()}.p12",
            alias = "upload",
            storePass = "secret123",
            keyPass = "secret123",
            commonName = "Nimatiq Unit Test",
            organization = "Nimatiq",
            country = "BR",
            validityYears = 25
        )

        assertTrue(file.exists())
        assertEquals("upload", result.primaryAlias)
        assertTrue(result.sha256.isNotBlank())
        assertTrue(result.subjectDn.contains("Nimatiq Unit Test"))
        val expiresAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(result.validUntil)
        val minimumExpectedExpiry = Calendar.getInstance().apply { add(Calendar.YEAR, 24) }.time
        assertTrue("A validade do certificado precisa estar pelo menos 24 anos à frente, não em 1951.", expiresAt!!.after(minimumExpectedExpiry))
    }

    @Test
    fun `shell execution engine runs real command and respects exit code`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val shell = ShellExecutionEngine(context)
        val updates = shell.executeCommandStream(
            sessionId = "test_session",
            rawCommand = "echo nimatiq_real_exec",
            currentDir = shell.workspaceRoot.absolutePath,
            sessionEnv = emptyMap(),
            settings = EnvironmentSettings(),
            runnerToken = "",
            githubToken = ""
        ).toList()

        val stdout = updates.mapNotNull { it.line?.text }
        val exitCode = updates.mapNotNull { it.finishedExitCode }.lastOrNull()
        assertTrue(stdout.any { it.contains("nimatiq_real_exec") })
        assertEquals(0, exitCode)
    }
}
