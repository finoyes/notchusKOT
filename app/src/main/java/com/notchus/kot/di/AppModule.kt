package com.notchus.kot.di

import android.content.Context
import androidx.room.Room
import com.notchus.kot.ai.AiClassifier
import com.notchus.kot.ai.ClaudeClassifier
import com.notchus.kot.ai.OnDeviceClassifier
import com.notchus.kot.data.AppDatabase
import com.notchus.kot.data.NoteDao
import com.notchus.kot.ui.SettingsManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "notchus_db"
        ).addMigrations(AppDatabase.MIGRATION_1_2).build()
    }

    @Provides
    @Singleton
    fun provideNoteDao(db: AppDatabase): NoteDao {
        return db.noteDao()
    }

    @Provides
    @Singleton
    fun provideAiClassifier(
        settingsManager: SettingsManager,
        claudeClassifier: ClaudeClassifier,
        onDeviceClassifier: OnDeviceClassifier
    ): AiClassifier {
        return when (settingsManager.getAiMode()) {
            "cloud" -> claudeClassifier
            "local" -> onDeviceClassifier
            else -> {
                // Auto mode: use cloud if API key is set, otherwise on-device
                if (settingsManager.getApiKey() != null) claudeClassifier
                else onDeviceClassifier
            }
        }
    }
}
