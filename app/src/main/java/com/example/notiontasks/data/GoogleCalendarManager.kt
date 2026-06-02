@file:Suppress("DEPRECATION")
package com.example.notiontasks.data

import android.content.Context
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.calendar.Calendar
import com.google.api.services.calendar.CalendarScopes
import com.google.api.services.calendar.model.Event
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoogleCalendarManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val jsonFactory = GsonFactory.getDefaultInstance()
    private val transport = NetHttpTransport()

    private val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .requestScopes(Scope(CalendarScopes.CALENDAR))
        .build()

    private val signInClient = GoogleSignIn.getClient(context, gso)

    fun getSignInIntent() = signInClient.signInIntent

    fun getLastSignedInAccount(): GoogleSignInAccount? = GoogleSignIn.getLastSignedInAccount(context)

    fun signOut(onComplete: () -> Unit) {
        signInClient.signOut().addOnCompleteListener { onComplete() }
    }

    suspend fun getCalendarService(account: GoogleSignInAccount): Calendar = withContext(Dispatchers.IO) {
        val googleAccount = account.account ?: throw IllegalStateException("Le compte Google n'est pas correctement configuré (email manquant).")
        val credential = GoogleAccountCredential.usingOAuth2(
            context,
            listOf(CalendarScopes.CALENDAR)
        ).apply {
            selectedAccount = googleAccount
        }

        Calendar.Builder(transport, jsonFactory, credential)
            .setApplicationName("NotionTasks")
            .build()
    }

    suspend fun fetchEvents(account: GoogleSignInAccount): List<CalendarEvent> = withContext(Dispatchers.IO) {
        val service = getCalendarService(account)
        val now = com.google.api.client.util.DateTime(System.currentTimeMillis())
        
        // On récupère la liste de tous les calendriers de l'utilisateur
        val calendarList = service.calendarList().list().execute().items ?: emptyList()
        val allEvents = mutableListOf<CalendarEvent>()

        calendarList.forEach { calendar ->
            try {
                val events = service.events().list(calendar.id)
                    .setTimeMin(now)
                    .setMaxResults(250)
                    .setOrderBy("startTime")
                    .setSingleEvents(true)
                    .execute()
                
                val googleItems = events.items ?: emptyList()
                allEvents.addAll(googleItems.map { it.toCalendarEvent(calendar.summary ?: "Google Calendar") })
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        
        allEvents
    }

    suspend fun createEvent(
        account: GoogleSignInAccount,
        title: String,
        startDate: LocalDate,
        endDate: LocalDate? = null,
        startTime: LocalTime? = null,
        endTime: LocalTime? = null,
        location: String? = null,
        description: String? = null
    ): Unit = withContext(Dispatchers.IO) {
        val service = getCalendarService(account)
        val event = Event().apply {
            summary = title
            this.location = location
            this.description = description
            
            val finalEndDate = endDate ?: startDate

            if (startTime != null) {
                val startDateTime = java.time.ZonedDateTime.of(startDate, startTime, ZoneId.systemDefault())
                val endDateTime = if (endTime != null) {
                    java.time.ZonedDateTime.of(finalEndDate, endTime, ZoneId.systemDefault())
                } else {
                    startDateTime.plusHours(1)
                }
                
                start = com.google.api.services.calendar.model.EventDateTime().setDateTime(
                    com.google.api.client.util.DateTime(startDateTime.toInstant().toEpochMilli())
                )
                end = com.google.api.services.calendar.model.EventDateTime().setDateTime(
                    com.google.api.client.util.DateTime(endDateTime.toInstant().toEpochMilli())
                )
            } else {
                val googleStartDate = com.google.api.client.util.DateTime(startDate.toString())
                start = com.google.api.services.calendar.model.EventDateTime().setDate(googleStartDate)
                // Google all-day end date is exclusive, so we add 1 day to the final inclusive end date
                val googleEndDate = com.google.api.client.util.DateTime(finalEndDate.plusDays(1).toString())
                end = com.google.api.services.calendar.model.EventDateTime().setDate(googleEndDate)
            }
        }

        service.events().insert("primary", event).execute()
    }

    private fun Event.toCalendarEvent(calendarName: String = "Google Calendar"): CalendarEvent {
        val startNode = this.start
        val endNode = this.end

        val startDateTime = startNode?.dateTime ?: startNode?.date
        val endDateTime = endNode?.dateTime ?: endNode?.date
        
        val isAllDay = startNode?.dateTime == null

        val (startDate, startTime) = parseGoogleDateTime(startDateTime, isAllDay)
        val (endDate, endTime) = parseGoogleDateTime(endDateTime, isAllDay)

        // Google all-day events end at 00:00:00 of the next day.
        // We want the last inclusive day for display logic if it's multiple days.
        val finalEndDate = if (isAllDay && endDate != null && startDate != null && endDate > startDate) {
            try {
                LocalDate.parse(endDate).minusDays(1).toString()
            } catch (e: Exception) {
                endDate
            }
        } else {
            endDate
        }

        return CalendarEvent(
            id = id ?: "unknown_${System.currentTimeMillis()}",
            title = summary ?: "Sans titre",
            startDate = startDate ?: "",
            endDate = finalEndDate,
            startTime = startTime,
            endTime = endTime,
            location = location,
            description = description,
            color = 0xFF4285F4.toInt(), // Google Blue
            sourceName = calendarName
        )
    }

    private fun parseGoogleDateTime(dateTime: com.google.api.client.util.DateTime?, isAllDay: Boolean): Pair<String?, String?> {
        if (dateTime == null) return null to null
        
        return if (isAllDay) {
            // Format: yyyy-MM-dd
            val dateStr = dateTime.toStringRfc3339().take(10)
            dateStr to null
        } else {
            // Format: yyyy-MM-dd'T'HH:mm:ss.SSSZ
            val instant = java.time.Instant.ofEpochMilli(dateTime.value)
            val zonedDateTime = instant.atZone(ZoneId.systemDefault())
            val datePart = zonedDateTime.toLocalDate().toString()
            val timePart = zonedDateTime.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
            datePart to timePart
        }
    }
}
