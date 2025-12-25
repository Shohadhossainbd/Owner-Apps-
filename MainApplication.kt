package com.rohan.smartemilocker

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.lock.LockManager
import com.rohan.smartemilocker.service.DeviceMonitorService

class MainApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        
        // Initialize secure storage
        SecureStorage.initialize(this)
        
        // Create notification channels
        createNotificationChannels()
        
        // Check if device is already provisioned
        checkProvisionStatus()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = 
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // EMI Alert Channel
            val emiChannel = NotificationChannel(
                CHANNEL_EMI_ALERTS,
                "EMI Payment Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for EMI payments and device status"
            }

            // Command Channel
            val commandChannel = NotificationChannel(
                CHANNEL_COMMANDS,
                "Remote Commands",
                NotificationManager.IMPORTANCE_MAX
            ).apply {
                description = "Remote lock/unlock commands"
                setSound(null, null) // Silent notifications
                lockscreenVisibility = NotificationChannel.VISIBILITY_PUBLIC
            }

            // Device Monitor Channel
            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR,
                "Device Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors device status"
                setShowBadge(false)
            }

            notificationManager.createNotificationChannels(
                listOf(emiChannel, commandChannel, monitorChannel)
            )
        }
    }

    private fun checkProvisionStatus() {
        val isProvisioned = SecureStorage.isDeviceProvisioned(this)
        
        if (isProvisioned) {
            // Start monitoring service
            DeviceMonitorService.startIfNeeded(this)
            
            // Check if device should be locked
            LockManager.checkAndLockIfDue(this)
        }
    }

    companion object {
        const val CHANNEL_EMI_ALERTS = "emi_alerts"
        const val CHANNEL_COMMANDS = "emi_commands"
        const val CHANNEL_MONITOR = "device_monitor_channel"
    }
}