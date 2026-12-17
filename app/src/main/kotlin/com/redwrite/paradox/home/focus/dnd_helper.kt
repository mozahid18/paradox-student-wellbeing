package com.redwrite.paradox.home.focus

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Helper for Do Not Disturb (DND) integration.
 *
 * DND access requires manual user grant via:
 *   Settings → Apps → Special access → Do Not Disturb access
 */
object DndHelper {

    /**
     * Returns true if the app has been granted DND access.
     */
    fun isAccessGranted(context: Context): Boolean {
        return try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.isNotificationPolicyAccessGranted
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Opens the system settings screen where the user can grant DND access.
     */
    fun openAccessSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            // Some OEMs may not support this action — silently ignore
        }
    }

    /**
     * Enables DND (Priority mode) and returns the previous interruption filter
     * so we can restore it later. Returns null if access was not granted or the
     * call failed.
     */
    fun enableDnd(context: Context): Int? {
        return try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.isNotificationPolicyAccessGranted) return null
            val previous = nm.currentInterruptionFilter
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            previous
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Restores the interruption filter that was active before enableDnd().
     */
    fun restoreDnd(context: Context, previousFilter: Int) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.isNotificationPolicyAccessGranted) return
            nm.setInterruptionFilter(previousFilter)
        } catch (_: Exception) {
            // Silently ignore — access may have been revoked
        }
    }
}