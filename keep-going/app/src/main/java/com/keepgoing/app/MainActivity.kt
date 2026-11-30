package com.keepgoing.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.keepgoing.app.data.AppSettings
import com.keepgoing.app.data.NoteEntity
import com.keepgoing.app.ui.editor.EditorScreen
import com.keepgoing.app.ui.home.HomeScreen
import com.keepgoing.app.ui.labels.LabelsScreen
import com.keepgoing.app.ui.places.PlacesScreen
import com.keepgoing.app.ui.settings.SettingsScreen
import com.keepgoing.app.ui.theme.KeepGoingTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingRoute by mutableStateOf<String?>(null)
    private var importing by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)

        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val s = settings ?: AppSettings()
            KeepGoingTheme(themeMode = s.themeMode, dynamicColor = s.dynamicColor) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    val nav = rememberNavController()
                    AppNavHost(nav)
                    LaunchedEffect(pendingRoute) {
                        pendingRoute?.let { route ->
                            nav.navigate(route) { launchSingleTop = true }
                            pendingRoute = null
                        }
                    }
                    importing?.let { ImportOverlay(it) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            ACTION_OPEN_NOTE -> {
                val id = intent.getLongExtra(EXTRA_NOTE_ID, -1)
                if (id > 0) pendingRoute = Routes.note(id)
            }
            ACTION_NEW_NOTE -> pendingRoute = Routes.newNote("text")
            ACTION_NEW_LIST -> pendingRoute = Routes.newNote("list")
            ACTION_NEW_PHOTO -> pendingRoute = Routes.newNote("image")
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> handleShare(intent)
        }
    }

    private fun handleShare(intent: Intent) {
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val streams: List<Uri> = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        val repo = container.repository
        lifecycleScope.launch {
            if (text.isNotBlank() && container.mapsResolver.looksLikeMaps(text)) {
                importing = "Getting place from Google Maps…"
                val shared = runCatching { container.mapsResolver.resolve(text) }.getOrNull()
                importing = null
                val place = shared?.place
                val id = repo.createNote(
                    NoteEntity(
                        title = place?.name ?: shared?.title ?: subject,
                        content = place?.address ?: shared?.body ?: text,
                    )
                )
                if (place != null) {
                    container.pendingSharedPlace = place
                    pendingRoute = Routes.note(id, reminder = "place")
                } else {
                    pendingRoute = Routes.note(id)
                }
                return@launch
            }
            if (text.isBlank() && subject.isBlank() && streams.isEmpty()) return@launch
            val id = repo.createNote(NoteEntity(title = subject, content = text))
            streams.filter { uri ->
                val type = contentResolver.getType(uri) ?: intent.type.orEmpty()
                type.startsWith("image/")
            }.forEach { repo.addImage(id, it) }
            pendingRoute = Routes.note(id)
        }
    }

    companion object {
        const val ACTION_OPEN_NOTE = "com.keepgoing.app.action.OPEN_NOTE"
        const val ACTION_NEW_NOTE = "com.keepgoing.app.action.NEW_NOTE"
        const val ACTION_NEW_LIST = "com.keepgoing.app.action.NEW_LIST"
        const val ACTION_NEW_PHOTO = "com.keepgoing.app.action.NEW_PHOTO"
        const val EXTRA_NOTE_ID = "note_id"
    }
}

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val LABELS = "labels"
    const val PLACES = "places"
    const val NOTE = "note/{id}?type={type}&label={label}&reminder={reminder}"

    fun note(id: Long, reminder: String = "") = "note/$id?reminder=$reminder"
    fun newNote(type: String, labelId: Long = -1) =
        if (type == "place") "note/-1?type=text&label=$labelId&reminder=place"
        else "note/-1?type=$type&label=$labelId"
}

@Composable
private fun AppNavHost(nav: NavHostController) {
    val dur = 280
    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { fadeIn(tween(dur)) + slideInHorizontally(tween(dur)) { it / 10 } },
        exitTransition = { fadeOut(tween(dur / 2)) },
        popEnterTransition = { fadeIn(tween(dur)) },
        popExitTransition = { fadeOut(tween(dur / 2)) + slideOutHorizontally(tween(dur)) { it / 10 } },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenNote = { nav.navigate(Routes.note(it)) },
                onNewNote = { type, label -> nav.navigate(Routes.newNote(type, label)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onEditLabels = { nav.navigate(Routes.LABELS) },
                onOpenPlaces = { nav.navigate(Routes.PLACES) },
            )
        }
        composable(
            Routes.NOTE,
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("type") { type = NavType.StringType; defaultValue = "text" },
                navArgument("label") { type = NavType.LongType; defaultValue = -1L },
                navArgument("reminder") { type = NavType.StringType; defaultValue = "" },
            ),
        ) {
            EditorScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { nav.popBackStack() }, onOpenPlaces = { nav.navigate(Routes.PLACES) })
        }
        composable(Routes.LABELS) { LabelsScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.PLACES) { PlacesScreen(onBack = { nav.popBackStack() }) }
    }
}

@Composable
private fun ImportOverlay(text: String) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(
                Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator()
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
