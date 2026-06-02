package com.example.notiontasks.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ICalEventDao {
    @Query("SELECT * FROM ical_events")
    fun getAllEventsFlow(): Flow<List<ICalEventEntity>>

    @Query("SELECT * FROM ical_events WHERE startDate >= :today OR endDate >= :today")
    fun getUpcomingEventsFlow(today: String): Flow<List<ICalEventEntity>>

    @Query("SELECT * FROM ical_events WHERE startDate >= :today OR endDate >= :today")
    suspend fun getUpcomingEventsSync(today: String): List<ICalEventEntity>

    @Query("SELECT * FROM ical_events WHERE sourceUrl = :sourceUrl")
    suspend fun getEventsBySource(sourceUrl: String): List<ICalEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<ICalEventEntity>)

    @Query("DELETE FROM ical_events WHERE sourceUrl = :sourceUrl")
    suspend fun deleteEventsBySource(sourceUrl: String)

    @Query("DELETE FROM ical_events WHERE id = :eventId")
    suspend fun deleteEventById(eventId: String)

    @Query("DELETE FROM ical_events")
    suspend fun clearAllEvents()

    @Transaction
    suspend fun refreshEventsForSource(sourceUrl: String, events: List<ICalEventEntity>) {
        deleteEventsBySource(sourceUrl)
        insertEvents(events)
    }
}
