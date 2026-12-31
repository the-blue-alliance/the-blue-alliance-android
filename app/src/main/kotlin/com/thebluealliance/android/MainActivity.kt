package com.thebluealliance.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.deeplink.DeepLinkRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.thebluealliance.android.config.ThemePreferences
import com.thebluealliance.android.config.applyAppNightMode
import com.thebluealliance.android.config.mayDrawFirstFrame
import com.thebluealliance.android.data.repository.SeasonRepository
import com.thebluealliance.android.data.sync.DataSyncManager
import com.thebluealliance.android.messaging.DeviceRegistrationManager
import com.thebluealliance.android.messaging.NotificationBuilder
import com.thebluealliance.android.navigation.KeyboardShortcut
import com.thebluealliance.android.navigation.Screen
import com.thebluealliance.android.navigation.ShortcutAction
import com.thebluealliance.android.navigation.TbaDeepLinks
import com.thebluealliance.android.ui.TBAApp
import com.thebluealliance.android.widget.TeamTrackingWidgetOpenAction
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    // Lazy, and fetched off main: none of these is needed for the first frame.
    @Inject lateinit var firebaseAuth: Lazy<FirebaseAuth>

    @Inject lateinit var dataSyncManager: Lazy<DataSyncManager>

    @Inject lateinit var deviceRegistrationManager: Lazy<DeviceRegistrationManager>

    @Inject lateinit var seasons: Lazy<SeasonRepository>

    @Inject lateinit var themePreferences: ThemePreferences

    private val deepLinks = TbaDeepLinks()

    /** Whether the first composition has the stored theme, not the system default. */
    private var themeResolved = false

    /**
     * Back stacks from intents delivered to an already-running Activity (see [onNewIntent]).
     *
     * [onCreate] can only route the intent the Activity was launched with, so warm deep links —
     * browser links, notification taps, `am start` — need their own channel into the navigation
     * that [com.thebluealliance.android.navigation.TBANavigation] collects.
     */
    private val newIntentRoutes =
        MutableSharedFlow<List<NavKey>>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    val intentRoutes: SharedFlow<List<NavKey>> = newIntentRoutes.asSharedFlow()

    /**
     * App-wide keyboard shortcuts, caught once here rather than per screen. Compose only sees key
     * events while something has focus, but the Activity gets every key the UI leaves unhandled.
     */
    private val pressedShortcuts =
        MutableSharedFlow<ShortcutAction>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    val keyboardShortcuts: SharedFlow<ShortcutAction> = pressedShortcuts.asSharedFlow()

    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            Log.d("MainActivity", "Notification permission granted: $granted")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        // A NEW_TASK launch roots its own Task, so back should walk the synthetic hierarchy
        // rather than return straight to the app that sent the link.
        val isNewTask = intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0

        val launchBackStack = intent.backStack() ?: listOf(Screen.Events())

        setContent {
            TBAApp(
                launchBackStack = launchBackStack,
                isNewTask = isNewTask,
                themePreferences = themePreferences,
                seasons = seasons,
                onThemeResolved = { themeResolved = true },
            )
        }
        startInStoredTheme()

        // Register device if already signed in
        lifecycleScope.launch(Dispatchers.Default) {
            deviceRegistrationManager.get().registerIfNeeded()
        }

        // Sync missing event years and team pages for comprehensive search
        lifecycleScope.launch(Dispatchers.Default) { dataSyncManager.get().syncIfNeeded() }
    }

    /**
     * Keeps the first frame from drawing in the system theme when the user picked Light or Dark.
     *
     * On API 31+ the system is told the theme whenever it changes, so later cold starts open in
     * it with nothing to wait for. Older APIs have no per-app night mode, so the starting window
     * stays up until the composition has the stored theme, or for at most
     * [com.thebluealliance.android.config.FIRST_FRAME_HOLD_TIMEOUT_MS].
     */
    private fun startInStoredTheme() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lifecycleScope.launch(Dispatchers.IO) {
                themePreferences.themeModeFlow.distinctUntilChanged().collect { mode ->
                    applicationContext.applyAppNightMode(mode)
                }
            }
            return
        }
        val content = findViewById<View>(android.R.id.content)
        val holdStart = SystemClock.uptimeMillis()
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    // A cancelled draw is retried next frame, so this is polled until it passes.
                    val elapsed = SystemClock.uptimeMillis() - holdStart
                    if (!mayDrawFirstFrame(themeResolved, elapsed)) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }

    /**
     * The synthetic back stack for this intent, ending at its destination. Deep links carry their
     * hierarchy (see [TbaDeepLinks]); notification/widget extras are a lone destination.
     */
    private fun Intent.backStack(): List<NavKey>? =
        notificationDestination()?.let(::listOf)
            ?: data?.let { deepLinks.match(DeepLinkRequest(it)) }

    private fun Intent.notificationDestination(): NavKey? {
        val matchKey = getStringExtra(NotificationBuilder.EXTRA_MATCH_KEY)
        val eventKey = getStringExtra(NotificationBuilder.EXTRA_EVENT_KEY)
        val teamKey = getStringExtra(NotificationBuilder.EXTRA_TEAM_KEY)

        return when {
            matchKey != null -> Screen.MatchDetail(matchKey)
            teamKey != null && eventKey != null -> Screen.TeamEventDetail(teamKey, eventKey)
            eventKey != null -> Screen.EventDetail(eventKey)
            teamKey != null -> {
                val initialTab =
                    getIntExtra(
                        TeamTrackingWidgetOpenAction.EXTRA_INITIAL_TAB,
                        0,
                    )
                Screen.TeamDetail(teamKey, initialTab)
            }
            else -> null
        }
    }

    /**
     * Routes intents that arrive while this Activity is already running.
     *
     * The Activity is `singleTop`, so a deeplink or notification tap aimed at the running app is
     * delivered here instead of through a fresh [onCreate]. Publishing its back stack on
     * [intentRoutes] navigates the live back stack, rather than dropping the intent.
     *
     * Overrides the one-argument form: the `ComponentCaller` overload is only called on API 35+.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val backStack = intent.backStack()
        Log.d("MainActivity", "New intent: $intent -> $backStack")
        if (backStack == null) return
        newIntentRoutes.tryEmit(backStack)
    }

    /** Ctrl chords the UI leaves unhandled. */
    override fun onKeyShortcut(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean = onShortcutKey(event) || super.onKeyShortcut(keyCode, event)

    /** Keys without Ctrl the UI leaves unhandled, such as F5, or Alt+Left with nothing focused. */
    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean = (!event.isCtrlPressed && onShortcutKey(event)) || super.onKeyDown(keyCode, event)

    /**
     * Runs the shortcut [event] presses, if any, and reports whether it did. Holding the keys
     * doesn't repeat it. Also called from Compose for keys it would otherwise spend on focus.
     */
    fun onShortcutKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return false
        val action = KeyboardShortcut.match(event.keyCode, event.metaState) ?: return false
        pressedShortcuts.tryEmit(action)
        return true
    }

    /** Lists [KeyboardShortcut]s in the system Keyboard Shortcuts Helper (Meta+/). */
    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>?,
        menu: Menu?,
        deviceId: Int,
    ) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        // The helper already heads these groups with the app's name.
        data?.add(
            KeyboardShortcutGroup("Navigation", KeyboardShortcut.navigation.map { it.info() }),
        )
        data?.add(
            KeyboardShortcutGroup("Current screen", KeyboardShortcut.screen.map { it.info() }),
        )
    }

    private fun KeyboardShortcut.info() = KeyboardShortcutInfo(label, keyCode, modifiers)

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun startGoogleSignIn() {
        if (BuildConfig.DEBUG) {
            signInWithEmulator()
            return
        }

        val googleIdOption =
            GetGoogleIdOption
                .Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(getString(R.string.default_web_client_id))
                .build()

        val request =
            GetCredentialRequest
                .Builder()
                .addCredentialOption(googleIdOption)
                .build()

        lifecycleScope.launch {
            try {
                val credentialManager = CredentialManager.create(this@MainActivity)
                val result = credentialManager.getCredential(this@MainActivity, request)
                val googleIdToken = GoogleIdTokenCredential.createFrom(result.credential.data)
                val firebaseCredential =
                    GoogleAuthProvider.getCredential(
                        googleIdToken.idToken,
                        null,
                    )
                firebaseAuth.get().signInWithCredential(firebaseCredential).await()
                requestNotificationPermission()
            } catch (e: NoCredentialException) {
                Log.i("MainActivity", "No Google credential available", e)
            } catch (e: Exception) {
                Log.e("MainActivity", "Sign-in failed", e)
            }
        }
    }

    private fun signInWithEmulator() {
        lifecycleScope.launch {
            try {
                // The Firebase Auth emulator accepts a JSON object as a fake Google ID token
                val fakeIdToken =
                    """{"sub":"2","email":"user@thebluealliance.com","email_verified":true}"""
                val credential = GoogleAuthProvider.getCredential(fakeIdToken, null)
                firebaseAuth.get().signInWithCredential(credential).await()
                Log.d("MainActivity", "Emulator sign-in succeeded")
                requestNotificationPermission()
            } catch (e: Exception) {
                Log.e("MainActivity", "Emulator sign-in failed", e)
            }
        }
    }
}
