package com.rohan.smartemilocker.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.rohan.smartemilocker.MainApplication
import com.rohan.smartemilocker.R
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData
import com.rohan.smartemilocker.lock.LockManager
import com.rohan.smartemilocker.lock.LockScreenActivity
import java.util.*
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Foreground service that monitors device status, checks payment due dates,
 * and ensures device remains locked if payment is overdue.
 */
class DeviceMonitorService : Service() {

    private lateinit var executor: ScheduledExecutorService
    private var isMonitoring = false
    private var checkCount = 0

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "DeviceMonitorService created")
        
        executor = Executors.newSingleThreadScheduledExecutor()
        startForegroundService()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "DeviceMonitorService started")
        
        if (!isMonitoring) {
            startMonitoring()
            isMonitoring = true
        }
        
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "DeviceMonitorService destroyed")
        
        stopMonitoring()
        isMonitoring = false
    }

    private fun startForegroundService() {
        // Create notification channel
        createNotificationChannel()
        
        // Create notification
        val notification = createNotification()
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Device Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors device status and payment due dates"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val customerData = SecureStorage.getCustomerData(this)
        
        val contentText = if (customerData != null) {
            "Monitoring: ${customerData.customerName} - Next payment: ${customerData.nextInstallmentDate}"
        } else {
            "Device not provisioned"
        }
        
        val intent = Intent(this, LockScreenActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Rohan EMI Locker")
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    private fun startMonitoring() {
        Log.d(TAG, "Starting device monitoring")
        
        // Check immediately
        executor.execute { checkDeviceStatus() }
        
        // Schedule periodic checks (every 1 hour)
        executor.scheduleAtFixedRate(
            { checkDeviceStatus() },
            1, 1, TimeUnit.HOURS
        )
        
        // Schedule payment check (every 6 hours)
        executor.scheduleAtFixedRate(
            { checkPaymentStatus() },
            6, 6, TimeUnit.HOURS
        )
    }

    private fun stopMonitoring() {
        Log.d(TAG, "Stopping device monitoring")
        
        executor.shutdown()
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow()
            }
        } catch (e: InterruptedException) {
            executor.shutdownNow()
        }
    }

    private fun checkDeviceStatus() {
        checkCount++
        Log.d(TAG, "Device check #$checkCount")
        
        // 1. Check if device is provisioned
        if (!SecureStorage.isDeviceProvisioned(this)) {
            Log.d(TAG, "Device not provisioned, stopping service")
            stopSelf()
            return
        }
        
        // 2. Check if Device Owner is still active
        if (!com.rohan.smartemilocker.receiver.DeviceOwnerReceiver.isAdminEnabled(this)) {
            Log.w(TAG, "Device Owner not active, attempting to reactivate")
            // Try to reactivate
            reactivateDeviceOwner()
        }
        
        // 3. Check SIM card (anti-theft)
        checkSimCard()
        
        // 4. Check if device is in correct lock state
        enforceLockState()
        
        // 5. Update notification
        updateNotification()
    }

    private fun checkPaymentStatus() {
        Log.d(TAG, "Checking payment status")
        
        val customerData = SecureStorage.getCustomerData(this) ?: return
        
        // Check if payment is overdue
        if (customerData.shouldLockDevice()) {
            Log.d(TAG, "Payment overdue, locking device")
            LockManager.lockDevice(this)
            
            // Send alert to dealer
            sendOverdueAlert(customerData)
        } else {
            Log.d(TAG, "Payment status OK")
        }
        
        // Check if device should be unlocked
        if (!customerData.shouldLockDevice() && LockManager.isDeviceLocked(this)) {
            Log.d(TAG, "Payment made, unlocking device")
            LockManager.unlockDevice(this)
        }
    }

    private fun checkSimCard() {
        try {
            val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager
            val currentSim = telephonyManager.simSerialNumber ?: ""
            
            val prefs = getSharedPreferences("RohanEMI", Context.MODE_PRIVATE)
            val originalSim = prefs.getString("original_sim", "")
            
            if (originalSim.isNotEmpty() && currentSim != originalSim) {
                Log.w(TAG, "SIM card changed! Original: $originalSim, Current: $currentSim")
                
                // Lock device immediately
                LockManager.lockDevice(this)
                
                // Send theft alert
                sendTheftAlert(currentSim)
                
                // Save new SIM (in case it's legit)
                prefs.edit().putString("original_sim", currentSim).apply()
            } else if (originalSim.isEmpty() && currentSim.isNotEmpty()) {
                // First time, save SIM
                prefs.edit().putString("original_sim", currentSim).apply()
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission denied for SIM check", e)
        }
    }

    private fun enforceLockState() {
        val shouldBeLocked = LockManager.shouldDeviceBeLocked(this)
        val isLocked = LockManager.isDeviceLocked(this)
        
        if (shouldBeLocked && !isLocked) {
            Log.d(TAG, "Device should be locked but isn't, locking now")
            LockManager.lockDevice(this)
        } else if (!shouldBeLocked && isLocked) {
            Log.d(TAG, "Device should be unlocked but isn't, unlocking now")
            LockManager.unlockDevice(this)
        }
    }

    private fun reactivateDeviceOwner() {
        // Try to re-enable Device Owner through broadcast
        val intent = Intent("android.app.action.ADD_DEVICE_ADMIN")
        intent.putExtra(
            "android.app.extra.DEVICE_ADMIN",
            android.content.ComponentName(this, com.rohan.smartemilocker.receiver.DeviceOwnerReceiver::class.java)
        )
        intent.putExtra(
            "android.app.extra.ADD_EXPLANATION",
            "Device Owner permissions required for EMI locker"
        )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun sendOverdueAlert(customerData: CustomerData) {
        try {
            val smsManager = android.telephony.SmsManager.getDefault()
            val message = "OVERDUE ALERT: ${customerData.customerName} (${customerData.deviceImei}) has overdue payment of ₹${customerData.getTotalDue()}"
            smsManager.sendTextMessage(
                customerData.dealerPhone,
                null,
                message,
                null,
                null
            )
            Log.d(TAG, "Overdue alert sent to dealer")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send overdue alert", e)
        }
    }

    private fun sendTheftAlert(newSim: String) {
        val customerData = SecureStorage.getCustomerData(this) ?: return
        
        try {
            val smsManager = android.telephony.SmsManager.getDefault()
            val message = "THEFT ALERT: SIM changed on device ${customerData.deviceImei}. Customer: ${customerData.customerName}. New SIM: $newSim"
            smsManager.sendTextMessage(
                customerData.dealerPhone,
                null,
                message,
                null,
                null
            )
            Log.d(TAG, "Theft alert sent to dealer")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send theft alert", e)
        }
    }

    private fun updateNotification() {
        val notification = createNotification()
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val TAG = "DeviceMonitorService"
        private const val CHANNEL_ID = "device_monitor_channel"
        private const val NOTIFICATION_ID = 1001
        
        fun startService(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(Intent(context, DeviceMonitorService::class.java))
            } else {
                context.startService(Intent(context, DeviceMonitorService::class.java))
            }
        }
        
        fun stopService(context: Context) {
            context.stopService(Intent(context, DeviceMonitorService::class.java))
        }
        
        fun startIfNeeded(context: Context) {
            if (SecureStorage.isDeviceProvisioned(context)) {
                startService(context)
            }
        }
    }
}