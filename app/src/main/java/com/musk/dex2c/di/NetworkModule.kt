package com.musk.dex2c.di

import android.content.Context
import androidx.room.Room
import com.musk.dex2c.data.local.AppDatabase
import com.musk.dex2c.data.local.ProcessingHistoryDao
import com.musk.dex2c.data.remote.DccApiService
import com.musk.dex2c.data.repository.DccRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val BASE_URL = "https://yourweburl.com/"

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        return OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.MINUTES) // Increased for large APK processing (up to 20 minutes)
            .writeTimeout(10, TimeUnit.MINUTES) // Increased for large file uploads (up to 10 minutes)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideDccApiService(retrofit: Retrofit): DccApiService {
        return retrofit.create(DccApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DATABASE_NAME
        ).build()
    }

    @Provides
    @Singleton
    fun provideProcessingHistoryDao(database: AppDatabase): ProcessingHistoryDao {
        return database.processingHistoryDao()
    }

    @Provides
    @Singleton
    fun provideDccRepository(apiService: DccApiService): DccRepository {
        return DccRepository(apiService)
    }
}
