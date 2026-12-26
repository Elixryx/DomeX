package com.elixryx.domex.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.elixryx.domex.data.model.Annotation
import com.elixryx.domex.data.model.DocumentRecord
import com.elixryx.domex.data.model.DocumentVersion
import com.elixryx.domex.data.model.QaMessage
import com.elixryx.domex.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow

@Dao
interface DomeXDao {
    // Preferences
    @Query("SELECT * FROM user_preferences WHERE id = 1")
    fun observePreferences(): Flow<UserPreferences?>

    @Query("SELECT * FROM user_preferences WHERE id = 1")
    suspend fun getPreferencesOnce(): UserPreferences?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(prefs: UserPreferences)

    // Documents
    @Query("SELECT * FROM documents ORDER BY updatedAtMs DESC")
    fun observeAllDocuments(): Flow<List<DocumentRecord>>

    @Query("SELECT * FROM documents WHERE id = :docId")
    suspend fun getDocumentById(docId: String): DocumentRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(record: DocumentRecord)

    @Query("DELETE FROM documents WHERE id = :docId")
    suspend fun deleteDocument(docId: String)

    @Query("DELETE FROM documents")
    suspend fun deleteAllDocuments()

    // Annotations
    @Query("SELECT * FROM annotations WHERE docId = :docId ORDER BY sectionIndex ASC, createdAtMs DESC")
    fun observeAnnotations(docId: String): Flow<List<Annotation>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotation(annotation: Annotation)

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun deleteAnnotation(id: String)

    @Query("DELETE FROM annotations WHERE docId = :docId")
    suspend fun deleteAnnotationsForDoc(docId: String)

    @Query("DELETE FROM annotations")
    suspend fun deleteAllAnnotations()

    // Q&A Messages
    @Query("SELECT * FROM qa_messages WHERE docId = :docId ORDER BY createdAtMs ASC")
    fun observeQaMessages(docId: String): Flow<List<QaMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQaMessage(message: QaMessage)

    @Query("DELETE FROM qa_messages WHERE docId = :docId")
    suspend fun deleteQaForDoc(docId: String)

    @Query("DELETE FROM qa_messages")
    suspend fun deleteAllQa()

    // Versions
    @Query("SELECT * FROM document_versions WHERE docId = :docId ORDER BY createdAtMs DESC")
    fun observeVersions(docId: String): Flow<List<DocumentVersion>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(version: DocumentVersion)

    @Query("DELETE FROM document_versions WHERE docId = :docId")
    suspend fun deleteVersionsForDoc(docId: String)

    @Query("DELETE FROM document_versions")
    suspend fun deleteAllVersions()
}

@Database(
    entities = [
        UserPreferences::class,
        DocumentRecord::class,
        Annotation::class,
        QaMessage::class,
        DocumentVersion::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class DomeXDatabase : RoomDatabase() {
    abstract fun dao(): DomeXDao

    companion object {
        @Volatile
        private var instance: DomeXDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documents ADD COLUMN driveFileId TEXT")
                db.execSQL("ALTER TABLE documents ADD COLUMN storageSource TEXT NOT NULL DEFAULT 'LOCAL'")
                db.execSQL("ALTER TABLE documents ADD COLUMN folderPath TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): DomeXDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DomeXDatabase::class.java,
                    "domex_local.db",
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
    }
}
