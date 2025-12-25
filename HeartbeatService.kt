package com.rohan.smartemilocker.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import com.rohan.smartemilocker.data.SecureStorage
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

class HeartbeatService : Service() {
    
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    
    companion object {
        private const val TAG = "HeartbeatService"
        const val ACTION_SEND_HEARTBEAT = "action_send_heartbeat"
        const val HEARTBEAT_INTERVAL_MINUTES = 15L // Send heartbeat every 15 minutes
    }
    
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "HeartbeatService created")
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SEND_HEARTBEAT -> {
                serviceScope.launch {
                    sendHeartbeat()
                }
            }
            else -> {
                // Start periodic heartbeats
                serviceScope.launch {
                    startHeartbeatLoop()
                }
            }
        }
        
        return START_STICKY
    }
    
    private suspend fun startHeartbeatLoop() {
        while (isActive) {
            sendHeartbeat()
            delay(HEARTBEAT_INTERVAL_MINUTES * 60 * 1000) // Convert minutes to milliseconds
        }
    }
    
    private suspend fun sendHeartbeat() {
        try {
            // Prepare heartbeat data
            val heartbeatData = mapOf(
                "device_id" to (android.os.Build.SERIAL ?: "unknown"),
                "timestamp" to System.currentTimeMillis(),
                "app_status" to getAppStatus(),
                "device_status" to getDeviceHeartbeatStatus(),
                "battery_level" to getBatteryLevel(),
                "is_online" to true,
                "version" to packageManager.getPackageInfo(packageName, 0).versionName
            )
            
            Log.d(TAG, "Heartbeat sent: $heartbeatData")
            
            // Store last heartbeat time
            SecureStorage.setLastHeartbeatTime(this@HeartbeatService, System.currentTimeMillis())
            
            // Check if device should be locked based on heartbeat failure
            checkHeartbeatHealth()
            
        } catch (e: Exception) {
            Log.e(TAG, "Heartbeat error: ${e.message}", e)
        }
    }
    
    private fun getAppStatus(): Map<String, Any> {
        return mapOf(
            "is_provisioned" to SecureStorage.isDeviceProvisioned(this),
            "is_device_owner" to SecureStorage.isDeviceOwnerEnabled(this),
            "is_locked" to SecureStorage.isDeviceLocked(this),
            "retailer_control" to SecureStorage.isRetailerControlEnabled(this)
        )
    }
    
    private fun getDeviceHeartbeatStatus(): Map<String, Any> {
        return mapOf(
            "model" to android.os.Build.MODEL,
            "android_version" to android.os.Build.VERSION.RELEASE,
            "sdk_version" to android.os.Build.VERSION.SDK_INT,
            "manufacturer" to android.os.Build.MANUFACTURER,
            "product" to android.os.Build.PRODUCT
        )
    }
    
    private fun getBatteryLevel(): Int {
        return try {
            val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            batteryIntent?.getIntExtra("level", -1) ?: -1
        } catch (e: Exception) {
            -1
        }
    }
    
    private fun checkHeartbeatHealth() {
        val lastHeartbeat = SecureStorage.getLastHeartbeatTime(this)
        val currentTime = System.currentTimeMillis()
        val timeDifference = currentTime - lastHeartbeat
        
        // If no heartbeat for more than 1 hour, device might be tampered with
        if (timeDifference > TimeUnit.HOURS.toMillis(1)) {
            Log.w(TAG, "Heartbeat health check failed: No heartbeat for ${timeDifference / 1000 / 60} minutes")
            
            // You can add logic here to trigger security measures
            // For example: send alert, lock device, etc.
        }
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
        Log.d(TAG, "HeartbeatService destroyed")
    }
}