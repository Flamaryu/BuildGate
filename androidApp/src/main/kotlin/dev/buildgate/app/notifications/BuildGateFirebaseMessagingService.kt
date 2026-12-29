package dev.buildgate.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dev.buildgate.app.BuildGateActivity
import dev.buildgate.app.R
import dev.buildgate.app.entities.notification.repository.PushTokenBridge

/**
 * Handles Firebase Cloud Messaging (FCM) push notifications for BuildGate:
 * - Bug replies, +25⚡ bounty awards, daily owner nudges, and Play Cohort Clock alerts.
 *
 * Activates automatically once `androidApp/google-services.json` is added to the project.
 */
class BuildGateFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        PushTokenBridge.onTokenReceived(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title
            ?: message.data["title"]
            ?: "BuildGate Hub"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: return
        val targetAppId = message.data["target_app_id"]
        val deepLinkUri = if (!targetAppId.isNullOrBlank()) {
            "buildgate://triage/$targetAppId"
        } else {
            "buildgate://queue"
        }
        showPushNotification(this, title, body, deepLinkUri)
    }

    companion object {
        const val CHANNEL_ID = "buildgate_push_alerts"

        fun syncFirebasePushTokenIfConfigured() {
            // Safely no-ops until androidApp/google-services.json initializes FirebaseApp
            runCatching {
                FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { token ->
                        if (!token.isNullOrBlank()) {
                            android.util.Log.d("BuildGateFCM", "Fetched FCM token (${token.take(12)}...)")
                            PushTokenBridge.onTokenReceived(token)
                        }
                    }
                    .addOnFailureListener { err ->
                        android.util.Log.w("BuildGateFCM", "Failed to fetch FCM token: ${err.message}")
                    }
            }.onFailure { err ->
                android.util.Log.w("BuildGateFCM", "FirebaseMessaging unavailable: ${err.message}")
            }
        }

        private fun showPushNotification(
            context: Context,
            title: String,
            body: String,
            deepLinkUri: String
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "BuildGate Alerts & Replies",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Bug report replies, Karma bounties, daily nudges, and graduation alerts"
                }
                nm.createNotificationChannel(channel)
            }

            val tapIntent = Intent(context, BuildGateActivity::class.java).apply {
                data = Uri.parse(deepLinkUri)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pending = PendingIntent.getActivity(
                context,
                title.hashCode(),
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pending)
                .build()

            nm.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
        }
    }
}
