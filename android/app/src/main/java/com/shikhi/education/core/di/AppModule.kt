package com.shikhi.education.core.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.shikhi.education.core.data.AuthRepository
import com.shikhi.education.core.data.CurriculumRepository
import com.shikhi.education.core.data.DefaultCurriculumRepository
import com.shikhi.education.core.data.DefaultSettingsRepository
import com.shikhi.education.core.data.FirebaseAuthRepository
import com.shikhi.education.core.data.FirestoreProfileRepository
import com.shikhi.education.core.data.ProfileRepository
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.database.CurriculumDao
import com.shikhi.education.core.database.ShikhiDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@javax.inject.Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides @Singleton
    fun provideFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ShikhiDatabase =
        Room.databaseBuilder(context, ShikhiDatabase::class.java, "shikhi.db")
            .fallbackToDestructiveMigration(dropAllTables = true) // cache only; safe to rebuild
            .build()

    @Provides
    fun provideCurriculumDao(db: ShikhiDatabase): CurriculumDao = db.curriculumDao()

    @Provides
    fun provideStudyDao(db: ShikhiDatabase): com.shikhi.education.core.database.StudyDao = db.studyDao()

    @Provides @Singleton @ApplicationScope
    fun provideApplicationScope(): kotlinx.coroutines.CoroutineScope =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    @Provides @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.settingsDataStore
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds abstract fun bindAuth(impl: FirebaseAuthRepository): AuthRepository
    @Binds abstract fun bindProfile(impl: FirestoreProfileRepository): ProfileRepository
    @Binds abstract fun bindCurriculum(impl: DefaultCurriculumRepository): CurriculumRepository
    @Binds abstract fun bindSettings(impl: DefaultSettingsRepository): SettingsRepository
    @Binds abstract fun bindStudy(impl: com.shikhi.education.core.data.DefaultStudyRepository): com.shikhi.education.core.data.StudyRepository
}
