package com.rohan.smartemilocker.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.rohan.smartemilocker.R
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData
import com.rohan.smartemilocker.lock.LockScreenActivity
import java.util.*
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PaymentCheckService : Service() {
    
    private lateinit var scheduler: ScheduledExecutorService
    private lateinit var notificationManager: NotificationManager
    
    companion object {
        const val CHANNEL_ID = "payment_check_channel"
        const val NOTIFICATION_ID = 102
        const val ACTION_CHECK_PAYMENT = "action_check_payment"
        const val CHECK_INTERVAL_HOURS = 24L // Check once per day
    }
    
    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
        scheduler = Executors.newScheduledThreadPool(1)
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Payment Monitoring",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Monitors EMI payment status"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CHECK_PAYMENT -> checkPaymentStatus()
            else -> startScheduledChecks()
        }
        
        // Show ongoing notification
        startForeground(NOTIFICATION_ID, createNotification())
        
        return START_STICKY
    }
    
    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("📅 EMI Payment Monitor")
            .setContentText("Monitoring payment due dates")
            .setSmallIcon(R.drawable.ic_payment)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
    }
    
    private fun startScheduledChecks() {
        scheduler.scheduleAtFixedRate(
            { checkPaymentStatus() },
            0,
            CHECK_INTERVAL_HOURS,
            TimeUnit.HOURS
        )
    }
    
    private fun checkPaymentStatus() {
        val customerData = SecureStorage.getCustomerData(this)
        customerData?.let { data ->
            val today = Date()
            val nextPaymentDate = data.nextInstallmentDate
            
            if (nextPaymentDate.before(today)) {
                // Payment is overdue
                showPaymentOverdueNotification(data)
                triggerDeviceLock()
            } else {
                // Check if payment is due soon (within 3 days)
                val threeDaysFromNow = Calendar.getInstance().apply {
                    time = today
                    add(Calendar.DAY_OF_MONTH, 3)
                }.time
                
                if (nextPaymentDate.before(threeDaysFromNow)) {
                    showPaymentReminderNotification(data)
                }
            }
        }
    }
    
    private fun showPaymentOverdueNotification(customerData: CustomerData) {
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("⚠️ EMI Payment Overdue!")
            .setContentText("Your payment of ₹${customerData.installmentAmount} is overdue")
            .setSmallIcon(R.drawable.ic_warning)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(103, notification)
    }
    
    private fun showPaymentReminderNotification(customerData: CustomerData) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🔔 EMI Payment Reminder")
            .setContentText("Payment of ₹${customerData.installmentAmount} due soon")
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(104, notification)
    }
    
    private fun triggerDeviceLock() {
        // Lock the device due to overdue payment
        SecureStorage.setDeviceLocked(this, true)
        
        val lockIntent = Intent(this, LockScreenActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("lock_reason", "payment_overdue")
        }
        startActivity(lockIntent)
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onDestroy() {
        super.onDestroy()
        scheduler.shutdown()
        stopForeground(true)
    }
}