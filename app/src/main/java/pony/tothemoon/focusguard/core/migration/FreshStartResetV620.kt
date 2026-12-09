package pony.tothemoon.focusguard.core.migration

import android.content.Context
import android.os.UserManager
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import pony.tothemoon.core.safety.LockSafetyDecisions
import java.io.File

/**
 * One-time per-device complete local data reset for v6.2.0-pro.
 *
 * Ensures every device starts with a clean local slate alongside the Firestore wipe.
 * Never touches Shizuku or system permissions.
 */
object FreshStartResetV620 {

    private const val TAG = "FreshStartResetV620"
    private const val MARKER_PREFS_NAME = "deepoff_migration_state"
    private const val KEY_RESET_DONE = "fresh_reset_v620_done"

    private val PRESERVED_PREF_FILES = setOf(
        "deepoff_migration_state.xml",
        "deepoff_remote_control.xml",
        "deepoff_update_etag_cache.xml",
    )

    @Volatile
    private var resetRanInThisProcess: Boolean = false

    /**
     * Runs the full one-time local wipe and FirebaseAuth sign-out if not yet completed.
     */
    fun runIfNeeded(context: Context) {
        if (wipeLocalStorageIfNeeded(context)) {
            signOutFirebaseIfResetRan()
        }
    }

    /**
     * Wipes local Room/SQLite databases, DataStore files, and non-preserved SharedPreferences
     * once per device. Call at the very top of Application.onCreate() BEFORE super.onCreate()
     * so Hilt singletons for Room and DataStore have not opened the old files yet.
     *
     * @return true if the one-time reset ran on this launch, false if already completed.
     */
    fun wipeLocalStorageIfNeeded(context: Context): Boolean {
        val userUnlocked = context.getSystemService(UserManager::class.java)?.isUserUnlocked == true
        if (!LockSafetyDecisions.shouldRunCredentialStorageWork(userUnlocked)) return false
        val markerPrefs = context.getSharedPreferences(MARKER_PREFS_NAME, Context.MODE_PRIVATE)
        if (markerPrefs.getBoolean(KEY_RESET_DONE, false)) {
            return false
        }

        // Persist marker synchronously first so a process restart can never loop.
        markerPrefs.edit().putBoolean(KEY_RESET_DONE, true).commit()
        resetRanInThisProcess = true

        Log.i(TAG, "Starting one-time v6.2.0 fresh-start local data reset")

        // 1. Delete all Room / SQLite database files
        runCatching {
            context.databaseList().forEach { dbName ->
                runCatching {
                    context.deleteDatabase(dbName)
                }.onFailure { e ->
                    Log.w(TAG, "Failed to delete database: $dbName", e)
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to enumerate/delete databases", e)
        }

        // 2. Delete all DataStore files
        runCatching {
            val datastoreDir = File(context.filesDir, "datastore")
            if (datastoreDir.exists()) {
                datastoreDir.listFiles()?.forEach { file ->
                    runCatching {
                        file.deleteRecursively()
                    }.onFailure { e ->
                        Log.w(TAG, "Failed to delete DataStore file: ${file.name}", e)
                    }
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to wipe DataStore directory", e)
        }

        // 3. Clear and delete all SharedPreferences except preserved files
        runCatching {
            val sharedPrefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
            if (sharedPrefsDir.exists()) {
                sharedPrefsDir.listFiles()?.forEach { file ->
                    val baseName = file.name.removeSuffix(".bak")
                    if (file.name in PRESERVED_PREF_FILES || baseName in PRESERVED_PREF_FILES) {
                        return@forEach
                    }
                    if (file.name.endsWith(".xml")) {
                        val prefName = file.name.removeSuffix(".xml")
                        runCatching {
                            context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
                                .edit()
                                .clear()
                                .commit()
                        }.onFailure { e ->
                            Log.w(TAG, "Failed to clear SharedPreferences: $prefName", e)
                        }
                    }
                    runCatching {
                        file.delete()
                    }.onFailure { e ->
                        Log.w(TAG, "Failed to delete SharedPreferences file: ${file.name}", e)
                    }
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to wipe SharedPreferences directory", e)
        }

        Log.i(TAG, "Completed one-time v6.2.0 local storage wipe")
        return true
    }

    /**
     * Signs out FirebaseAuth if [wipeLocalStorageIfNeeded] ran in this process so stale cached
     * user profiles from before the Firestore wipe do not linger. Call right after super.onCreate().
     */
    fun signOutFirebaseIfResetRan() {
        if (!resetRanInThisProcess) {
            return
        }
        runCatching {
            FirebaseAuth.getInstance().signOut()
            Log.i(TAG, "Signed out FirebaseAuth after v6.2.0 fresh-start reset")
        }.onFailure { e ->
            Log.w(TAG, "Failed to sign out FirebaseAuth after fresh-start reset", e)
        }
    }
}
