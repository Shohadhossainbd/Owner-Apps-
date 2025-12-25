package com.rohan.smartemilocker.boot  // ✅ Keep this as .boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.lock.LockManager
import com.rohan.smartemilocker.service.DeviceMonitorService

/**
 * Starts services when device boots up
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Boot received: ${intent.action}")
        
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || 
            intent.action == "android.intent.action.QUICKBOOT_POWERON" ||
            intent.action == "android.intent.action.LOCKED_BOOT_COMPLETED") {
            
            // Check if device is provisioned
            if (SecureStorage.isDeviceProvisioned(context)) {
                Log.d(TAG, "Device is provisioned, starting services")
                
                // Start monitoring service
                DeviceMonitorService.startService(context)
                
                // Check and lock if due (LockManager handles locking if needed)
                LockManager.checkAndLockIfDue(context)
            } else {
                Log.d(TAG, "Device not provisioned, not starting services")
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}