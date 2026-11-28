package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY lastOpenedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("UPDATE projects SET lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun touchLastOpened(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE projects SET boundKeystoreId = :keystoreId WHERE id = :projectId")
    suspend fun bindKeystore(projectId: String, keystoreId: String)

    @Query("UPDATE projects SET boundKeystoreId = '' WHERE boundKeystoreId = :keystoreId AND id != :keepProjectId")
    suspend fun clearOtherProjectLinksToKeystore(keystoreId: String, keepProjectId: String)

    @Query("UPDATE keystore_profiles SET boundProjectId = '' WHERE boundProjectId = :projectId AND id != :keepKeystoreId")
    suspend fun clearOtherKeystoreLinksToProject(projectId: String, keepKeystoreId: String)

    @Query("UPDATE keystore_profiles SET boundProjectId = :projectId WHERE id = :keystoreId")
    suspend fun setKeystoreProjectLink(keystoreId: String, projectId: String)

    @Query("UPDATE projects SET boundKeystoreId = '' WHERE id = :projectId AND boundKeystoreId = :keystoreId")
    suspend fun clearProjectKeystoreIfMatches(projectId: String, keystoreId: String)

    @Query("UPDATE keystore_profiles SET boundProjectId = '' WHERE id = :keystoreId AND boundProjectId = :projectId")
    suspend fun clearKeystoreProjectIfMatches(keystoreId: String, projectId: String)

    @Transaction
    suspend fun bindKeystoreToProjectConsistently(projectId: String, keystoreId: String) {
        clearOtherProjectLinksToKeystore(keystoreId, projectId)
        clearOtherKeystoreLinksToProject(projectId, keystoreId)
        bindKeystore(projectId, keystoreId)
        setKeystoreProjectLink(keystoreId, projectId)
    }

    @Transaction
    suspend fun unbindKeystoreFromProjectConsistently(projectId: String, keystoreId: String) {
        clearProjectKeystoreIfMatches(projectId, keystoreId)
        clearKeystoreProjectIfMatches(keystoreId, projectId)
    }

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)
}

@Dao
interface AppBaseDao {
    @Query("SELECT * FROM app_bases ORDER BY updatedAt DESC, name COLLATE NOCASE")
    fun observeAllBases(): Flow<List<AppBaseEntity>>

    @Query("SELECT * FROM app_bases WHERE id = :id LIMIT 1")
    suspend fun getBaseById(id: String): AppBaseEntity?

    @Query("SELECT * FROM app_bases WHERE projectId = :projectId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getBaseForProject(projectId: String): AppBaseEntity?

    @Query("SELECT * FROM app_bases WHERE boundKeystoreId = :keystoreId")
    suspend fun getBasesBoundToKeystore(keystoreId: String): List<AppBaseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBase(base: AppBaseEntity)

    @Query("UPDATE app_bases SET currentReferenceId = :referenceId, updatedAt = :updatedAt WHERE id = :baseId")
    suspend fun setCurrentReference(baseId: String, referenceId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE app_bases SET boundKeystoreId = '' WHERE boundKeystoreId = :keystoreId")
    suspend fun clearKeystoreFromBases(keystoreId: String)

    @Query("UPDATE app_bases SET boundKeystoreId = :keystoreId, updatedAt = :updatedAt WHERE id = :baseId")
    suspend fun setBaseKeystore(baseId: String, keystoreId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE keystore_profiles SET boundAppBaseId = :baseId WHERE id = :keystoreId")
    suspend fun setKeystoreBaseLink(keystoreId: String, baseId: String)

    @Query("UPDATE keystore_profiles SET boundAppBaseId = '' WHERE id = :keystoreId AND boundAppBaseId = :baseId")
    suspend fun clearKeystoreBaseIfMatches(keystoreId: String, baseId: String)

    @Transaction
    suspend fun bindKeystoreToBaseConsistently(baseId: String, keystoreId: String, previousKeystoreId: String) {
        if (previousKeystoreId.isNotBlank() && previousKeystoreId != keystoreId) {
            clearKeystoreBaseIfMatches(previousKeystoreId, baseId)
        }
        setBaseKeystore(baseId, keystoreId)
        setKeystoreBaseLink(keystoreId, baseId)
    }

    @Transaction
    suspend fun unbindKeystoreFromBaseConsistently(baseId: String, keystoreId: String) {
        clearKeystoreBaseIfMatches(keystoreId, baseId)
        setBaseKeystore(baseId, "")
    }
}

@Dao
interface ApkReferenceDao {
    @Query("SELECT * FROM apk_references ORDER BY createdAt DESC")
    fun observeAllReferences(): Flow<List<ApkReferenceEntity>>

    @Query("SELECT * FROM apk_references WHERE baseId = :baseId ORDER BY createdAt DESC")
    fun observeReferencesForBase(baseId: String): Flow<List<ApkReferenceEntity>>

    @Query("SELECT * FROM apk_references WHERE id = :id LIMIT 1")
    suspend fun getReferenceById(id: String): ApkReferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReference(reference: ApkReferenceEntity)

    @Query("DELETE FROM apk_references WHERE id = :id")
    suspend fun deleteReferenceById(id: String)

    @Query("UPDATE app_bases SET currentReferenceId = :replacementId, updatedAt = :updatedAt WHERE id = :baseId AND currentReferenceId = :referenceId")
    suspend fun replaceCurrentReferenceIfMatches(
        baseId: String,
        referenceId: String,
        replacementId: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM apk_references WHERE id = :referenceId AND baseId = :baseId")
    suspend fun deleteReferenceByIdFromBase(baseId: String, referenceId: String): Int

    @Transaction
    suspend fun deleteReferenceFromBase(
        baseId: String,
        referenceId: String,
        replacementReferenceId: String
    ): Int {
        replaceCurrentReferenceIfMatches(baseId, referenceId, replacementReferenceId)
        return deleteReferenceByIdFromBase(baseId, referenceId)
    }
}

@Dao
interface BuildRecordDao {
    @Query("SELECT * FROM build_records ORDER BY timestamp DESC")
    fun observeAllBuilds(): Flow<List<BuildRecordEntity>>

    @Query("SELECT * FROM build_records WHERE id = :id LIMIT 1")
    suspend fun getBuildById(id: String): BuildRecordEntity?

    @Query("SELECT * FROM build_records WHERE projectId = :projectId ORDER BY timestamp DESC")
    fun observeBuildsForProject(projectId: String): Flow<List<BuildRecordEntity>>

    @Query("SELECT * FROM build_records WHERE appBaseId = :baseId ORDER BY timestamp DESC")
    fun observeBuildsForBase(baseId: String): Flow<List<BuildRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBuild(record: BuildRecordEntity)

    @Query("DELETE FROM build_records WHERE id = :id")
    suspend fun deleteBuildById(id: String)
}

@Dao
interface KeystoreProfileDao {
    @Query("SELECT * FROM keystore_profiles ORDER BY createdAt DESC")
    fun observeAllKeystores(): Flow<List<KeystoreProfileEntity>>

    @Query("SELECT * FROM keystore_profiles WHERE id = :id LIMIT 1")
    suspend fun getKeystoreById(id: String): KeystoreProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKeystore(profile: KeystoreProfileEntity)

    @Query("UPDATE keystore_profiles SET category = :category, usageType = :usageType, boundAppBaseId = :baseId WHERE id = :id")
    suspend fun updateOrganization(id: String, category: String, usageType: String, baseId: String)

    @Query("DELETE FROM keystore_profiles WHERE id = :id")
    suspend fun deleteKeystoreById(id: String)

    @Query("UPDATE projects SET boundKeystoreId = '' WHERE boundKeystoreId = :id")
    suspend fun clearProjectBindingsForKeystore(id: String)

    @Query("UPDATE app_bases SET boundKeystoreId = '' WHERE boundKeystoreId = :id")
    suspend fun clearBaseBindingsForKeystore(id: String)

    @Transaction
    suspend fun deleteKeystoreAndDetachReferences(id: String) {
        clearProjectBindingsForKeystore(id)
        clearBaseBindingsForKeystore(id)
        deleteKeystoreById(id)
    }
}

@Dao
interface DiagnosticHistoryDao {
    @Query("SELECT * FROM diagnostic_history ORDER BY timestamp DESC")
    fun observeAllDiagnostics(): Flow<List<DiagnosticHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiagnostic(item: DiagnosticHistoryEntity)

    @Query("DELETE FROM diagnostic_history WHERE id = :id")
    suspend fun deleteDiagnosticById(id: String)
}
