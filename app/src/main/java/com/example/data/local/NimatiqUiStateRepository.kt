package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

private val Context.nimatiqUiStateStore by preferencesDataStore(name = "nimatiq_ui_state")

/** Small, non-secret navigation snapshot. Credentials must stay in SecurePreferencesManager. */
data class NimatiqSavedUiState(
    val route: String = "dashboard",
    val showProjectFiles: Boolean = false,
    val activeProjectId: String = "",
    val currentDirectory: String = ""
)

data class NimatiqEditorDraft(
    val projectId: String,
    val filePath: String,
    val currentDirectory: String,
    val content: String
)

class NimatiqUiStateRepository(context: Context) {
    private val appContext = context.applicationContext
    private val store = appContext.nimatiqUiStateStore

    suspend fun load(): NimatiqSavedUiState {
        val prefs = store.data.first()
        return NimatiqSavedUiState(
            route = prefs[KEY_ROUTE] ?: "dashboard",
            showProjectFiles = prefs[KEY_SHOW_FILES] ?: false,
            activeProjectId = prefs[KEY_PROJECT_ID].orEmpty(),
            currentDirectory = prefs[KEY_CURRENT_DIRECTORY].orEmpty()
        )
    }

    suspend fun saveShellState(
        route: String,
        showProjectFiles: Boolean,
        activeProjectId: String,
        currentDirectory: String
    ) {
        store.edit { prefs ->
            prefs[KEY_ROUTE] = route
            prefs[KEY_SHOW_FILES] = showProjectFiles
            prefs[KEY_PROJECT_ID] = activeProjectId
            prefs[KEY_CURRENT_DIRECTORY] = currentDirectory
        }
    }

    suspend fun saveActiveProjectId(projectId: String) {
        store.edit { it[KEY_PROJECT_ID] = projectId }
    }

    suspend fun loadEditorDraft(projectId: String): NimatiqEditorDraft? = withContext(Dispatchers.IO) {
        val file = draftFile(projectId)
        if (!file.isFile) return@withContext null
        runCatching {
            val json = JSONObject(file.readText())
            NimatiqEditorDraft(
                projectId = json.getString("projectId"),
                filePath = json.getString("filePath"),
                currentDirectory = json.optString("currentDirectory"),
                content = json.getString("content")
            )
        }.getOrNull()?.takeIf { it.projectId == projectId }
    }

    suspend fun saveEditorDraft(draft: NimatiqEditorDraft) = withContext(Dispatchers.IO) {
        // Avoid unbounded app-private snapshots for unusually large files.
        if (draft.content.length > MAX_DRAFT_CHARS) return@withContext
        val file = draftFile(draft.projectId)
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        val json = JSONObject()
            .put("projectId", draft.projectId)
            .put("filePath", draft.filePath)
            .put("currentDirectory", draft.currentDirectory)
            .put("content", draft.content)
        runCatching {
            temp.writeText(json.toString())
            if (!temp.renameTo(file)) {
                file.writeText(json.toString())
                temp.delete()
            }
        }
    }

    suspend fun clearEditorDraft(projectId: String) = withContext(Dispatchers.IO) {
        val file = draftFile(projectId)
        file.delete()
        File(file.parentFile, "${file.name}.tmp").delete()
    }

    private fun draftFile(projectId: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(projectId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(File(appContext.filesDir, "editor-drafts"), "$digest.json")
    }

    private companion object {
        val KEY_ROUTE = stringPreferencesKey("last_route")
        val KEY_SHOW_FILES = booleanPreferencesKey("show_project_files")
        val KEY_PROJECT_ID = stringPreferencesKey("active_project_id")
        val KEY_CURRENT_DIRECTORY = stringPreferencesKey("current_directory")
        const val MAX_DRAFT_CHARS = 5_000_000
    }
}
