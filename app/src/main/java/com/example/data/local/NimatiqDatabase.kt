package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.migration.Migration
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProjectEntity::class,
        AppBaseEntity::class,
        ApkReferenceEntity::class,
        BuildRecordEntity::class,
        KeystoreProfileEntity::class,
        DiagnosticHistoryEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class NimatiqDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun appBaseDao(): AppBaseDao
    abstract fun apkReferenceDao(): ApkReferenceDao
    abstract fun buildRecordDao(): BuildRecordDao
    abstract fun keystoreProfileDao(): KeystoreProfileDao
    abstract fun diagnosticHistoryDao(): DiagnosticHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: NimatiqDatabase? = null

        fun getInstance(context: Context): NimatiqDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NimatiqDatabase::class.java,
                    "nimatiq_build.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { INSTANCE = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE build_records ADD COLUMN logFull TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS app_bases (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, projectId TEXT NOT NULL DEFAULT '', category TEXT NOT NULL DEFAULT '', expectedApplicationId TEXT NOT NULL DEFAULT '', boundKeystoreId TEXT NOT NULL DEFAULT '', currentReferenceId TEXT NOT NULL DEFAULT '', createdAt INTEGER NOT NULL DEFAULT 0, updatedAt INTEGER NOT NULL DEFAULT 0)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_app_bases_projectId ON app_bases(projectId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_app_bases_currentReferenceId ON app_bases(currentReferenceId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS apk_references (id TEXT NOT NULL PRIMARY KEY, baseId TEXT NOT NULL, sourceType TEXT NOT NULL, artifactPath TEXT NOT NULL DEFAULT '', artifactSha256 TEXT NOT NULL DEFAULT '', applicationId TEXT NOT NULL DEFAULT '', versionName TEXT NOT NULL DEFAULT '', versionCode INTEGER NOT NULL DEFAULT 0, certificateSha256 TEXT NOT NULL DEFAULT '', signatureStatus TEXT NOT NULL DEFAULT 'UNKNOWN', createdAt INTEGER NOT NULL DEFAULT 0)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_apk_references_baseId ON apk_references(baseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_apk_references_artifactSha256 ON apk_references(artifactSha256)")
                db.execSQL("ALTER TABLE build_records ADD COLUMN appBaseId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE build_records ADD COLUMN observedApplicationId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE build_records ADD COLUMN observedVersionName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE build_records ADD COLUMN observedVersionCode INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE build_records ADD COLUMN observedSigningSha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE build_records ADD COLUMN observedSignatureStatus TEXT NOT NULL DEFAULT 'UNKNOWN'")
                db.execSQL("ALTER TABLE build_records ADD COLUMN artifactSha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE build_records ADD COLUMN verificationStatus TEXT NOT NULL DEFAULT 'NOT_VERIFIED'")
                db.execSQL("ALTER TABLE build_records ADD COLUMN verificationMessage TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE keystore_profiles ADD COLUMN category TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE keystore_profiles ADD COLUMN usageType TEXT NOT NULL DEFAULT 'UNSPECIFIED'")
                db.execSQL("ALTER TABLE keystore_profiles ADD COLUMN boundAppBaseId TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}
