package edu.androidsec.notes.reminder

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import edu.androidsec.notes.R

private const val PREFS_NAME = "notification_permission"
private const val KEY_PREVIOUS_DENIAL = "previous_denial"

@Composable
fun rememberNotificationPermission(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val permission = Manifest.permission.POST_NOTIFICATIONS
    var explanation by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }

    fun shouldExplainAgain() =
        activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission) } == true

    fun completeRequest() {
        preferences.edit().remove(KEY_PREVIOUS_DENIAL).apply()
        onGranted()
    }

    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        when {
            granted -> completeRequest()
            shouldExplainAgain() -> {
                preferences.edit().putBoolean(KEY_PREVIOUS_DENIAL, true).apply()
                Toast.makeText(context, R.string.permission_denied_toast, Toast.LENGTH_SHORT).show()
            }
            preferences.getBoolean(KEY_PREVIOUS_DENIAL, false) -> settings = true
            else -> Toast.makeText(context, R.string.permission_denied_toast, Toast.LENGTH_SHORT).show()
        }
    }

    val openSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.hasNotificationPermission()) completeRequest()
    }

    if (explanation) {
        AlertDialog(
            onDismissRequest = { explanation = false },
            title = { Text(stringResource(R.string.permission_rationale_title)) },
            text = { Text(stringResource(R.string.permission_rationale_text)) },
            confirmButton = {
                TextButton(onClick = {
                    explanation = false
                    request.launch(permission)
                }) { Text(stringResource(R.string.permission_rationale_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { explanation = false }) {
                    Text(stringResource(R.string.permission_rationale_cancel))
                }
            },
        )
    }

    if (settings) {
        AlertDialog(
            onDismissRequest = { settings = false },
            title = { Text(stringResource(R.string.permission_settings_title)) },
            text = { Text(stringResource(R.string.permission_settings_text)) },
            confirmButton = {
                TextButton(onClick = {
                    settings = false
                    openSettings.launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    })
                }) { Text(stringResource(R.string.permission_settings_open)) }
            },
            dismissButton = {
                TextButton(onClick = { settings = false }) {
                    Text(stringResource(R.string.permission_settings_cancel))
                }
            },
        )
    }

    return {
        when {
            context.hasNotificationPermission() -> completeRequest()
            shouldExplainAgain() || !preferences.getBoolean(KEY_PREVIOUS_DENIAL, false) -> explanation = true
            else -> settings = true
        }
    }
}

fun Context.hasNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
