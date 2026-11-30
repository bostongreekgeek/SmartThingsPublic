package com.keepgoing.app

import android.content.Context
import com.keepgoing.app.data.AppDatabase
import com.keepgoing.app.data.BackupManager
import com.keepgoing.app.data.NotesRepository
import com.keepgoing.app.data.Place
import com.keepgoing.app.data.SettingsRepository
import com.keepgoing.app.location.MapsLinkResolver
import com.keepgoing.app.location.PlaceSearch
import com.keepgoing.app.reminders.ReminderCoordinator
import com.keepgoing.app.ui.common.UiMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel

/** Simple manual dependency container (keeps the app light and start-up fast). */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val db: AppDatabase = AppDatabase.create(context)
    val settings = SettingsRepository(context)
    val reminders = ReminderCoordinator(context)
    val repository = NotesRepository(context, db, reminders)
    val backup = BackupManager(context, db, repository)
    val placeSearch = PlaceSearch(context)
    val mapsResolver = MapsLinkResolver(placeSearch)

    /** One-off messages shown on the home screen (e.g. "Note archived · Undo" after leaving the editor). */
    val messages = Channel<UiMessage>(Channel.BUFFERED)

    /** A place handed from a "Share from Google Maps" intent to the editor's reminder sheet. */
    @Volatile
    var pendingSharedPlace: Place? = null
}

val Context.container: AppContainer
    get() = (applicationContext as KeepGoingApp).container
