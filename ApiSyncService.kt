package com.rohan.smartemilocker.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ApiSyncService : Service() {
    
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private lateinit var client: OkHttpClient
    
    companion object {
        private const val TAG = "ApiSyncService"
        const val ACTION_SYNC_DATA = "action_sync_data"
        const val SYNC_INTERVAL_MINUTES = 60L // Sync every hour
        
        // API Endpoints (Configure these in your backend)
        const val BASE_URL = "https://api.rohan-smart-emi.com/v1/"
        const val SYNC_ENDPOINT = "device/sync"
        const val REPORT_ENDPOINT = "device/report"
    }
    
    override fun onCreate() {
        super.onCreate()
        
        client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
        
        Log.d(TAG, "ApiSyncService created")
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SYNC_DATA -> {
                serviceScope.launch {
                    syncDeviceData()
                }
            }
            else -> {
                // Start periodic sync
                serviceScope.launch {
                    startPeriodicSync()
                }
            }
        }
        
        return START_STICKY
    }
    
    private suspend fun startPeriodicSync() {
        while (isActive) {
            syncDeviceData()
            delay(SYNC_INTERVAL_MINUTES * 60 * 1000) // Convert minutes to milliseconds
        }
    }
    
    private suspend fun syncDeviceData() {
        try {
            val customerData = SecureStorage.getCustomerData(this@ApiSyncService)
            val deviceStatus = getDeviceStatus()
            
            val syncData = JSONObject().apply {
                put("device_id", android.os.Build.SERIAL ?: "unknown")
                put("device_model", android.os.Build.MODEL)
                put("android_version", android.os.Build.VERSION.RELEASE)
                put("app_version", packageManager.getPackageInfo(packageName, 0).versionName)
                put("timestamp", System.currentTimeMillis())
                
                customerData?.let { data ->
                    put("customer_id", data.customerId)
                    put("retailer_id", data.retailerId)
                    put("payment_status", getPaymentStatus(data))
                    put("next_payment_date", data.nextInstallmentDate.time)
                }
                
                put("device_status", deviceStatus)
                put("is_locked", SecureStorage.isDeviceLocked(this@ApiSyncService))
                put("is_provisioned", SecureStorage.isDeviceProvisioned(this@ApiSyncService))
            }
            
            val response = makeApiCall(SYNC_ENDPOINT, syncData.toString())
            
            if (response.isSuccessful) {
                Log.d(TAG, "Sync successful")
                processSyncResponse(response.body?.string())
            } else {
                Log.e(TAG, "Sync failed: ${response.code}")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Sync error: ${e.message}", e)
        }
    }
    
    private fun getDeviceStatus(): JSONObject {
        return JSONObject().apply {
            put("battery_level", getBatteryLevel())
            put("network_type", getNetworkType())
            put("storage_available", getAvailableStorage())
            put("last_unlock_time", SecureStorage.getLastUnlockTime(this@ApiSyncService))
        }
    }
    
    private fun getPaymentStatus(customerData: CustomerData): String {
        val today = System.currentTimeMillis()
        val nextPayment = customerData.nextInstallmentDate.time
        
        return if (today > nextPayment) "overdue" else "active"
    }
    
    private suspend fun makeApiCall(endpoint: String, jsonData: String): Response {
        return withContext(Dispatchers.IO) {
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val body = jsonData.toRequestBody(mediaType)
            
            val request = Request.Builder()
                .url("$BASE_URL$endpoint")
                .post(body)
                .addHeader("Content-Type", "application/json")
                .addHeader("Device-ID", android.os.Build.SERIAL ?: "unknown")
                .build()
            
            client.newCall(request).execute()
        }
    }
    
    private fun processSyncResponse(responseBody: String?) {
        responseBody?.let { body ->
            try {
                val json = JSONObject(body)
                
                // Process server commands
                if (json.has("commands")) {
                    val commands = json.getJSONArray("commands")
                    for (i in 0 until commands.length()) {
                        val command = commands.getJSONObject(i)
                        executeServerCommand(command)
                    }
                }
                
                // Update customer data if provided
                if (json.has("customer_data")) {
                    updateCustomerData(json.getJSONObject("customer_data"))
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error processing response: ${e.message}")
            }
        }
    }
    
    private fun executeServerCommand(command: JSONObject) {
        val action = command.getString("action")
        
        when (action) {
            "lock_device" -> {
                SecureStorage.setDeviceLocked(this, true)
                // Trigger lock screen
            }
            "unlock_device" -> {
                SecureStorage.setDeviceLocked(this, false)
                // Allow device usage
            }
            "update_payment" -> {
                // Update payment information
            }
            "send_notification" -> {
                // Show notification from server
            }
        }
    }
    
    private fun updateCustomerData(data: JSONObject) {
        // Update local customer data from server
    }
    
    // Helper methods for device info
    private fun getBatteryLevel(): Int {
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return batteryIntent?.getIntExtra("level", -1) ?: -1
    }
    
    private fun getNetworkType(): String {
        val connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val networkInfo = connectivityManager.activeNetworkInfo
        return networkInfo?.typeName ?: "unknown"
    }
    
    private fun getAvailableStorage(): Long {
        val path = filesDir
        val stat = android.os.StatFs(path.path)
        return stat.availableBlocksLong * stat.blockSizeLong
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
        client.dispatcher.executorService.shutdown()
        Log.d(TAG, "ApiSyncService destroyed")
    }
}