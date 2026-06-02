package com.example.notiontasks.di

import android.content.Context
import com.example.notiontasks.data.NotionApiService
import com.example.notiontasks.data.NotionRepository
import com.example.notiontasks.data.local.ICalEventDao
import com.example.notiontasks.data.local.TaskDao
import com.example.notiontasks.data.remote.IcsParser
import com.example.notiontasks.data.remote.NotionMapper
import okhttp3.OkHttpClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideNotionRepository(
        @ApplicationContext context: Context,
        apiService: NotionApiService,
        taskDao: TaskDao,
        icalDao: ICalEventDao,
        okHttpClient: OkHttpClient,
        icsParser: IcsParser,
        notionMapper: NotionMapper
    ): NotionRepository = NotionRepository(
        context,
        apiService,
        taskDao,
        icalDao,
        okHttpClient,
        icsParser,
        notionMapper
    )
}
