package com.rohan.smartemilocker.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.lock.LockManager

/**
 * Detects package changes to prevent uninstallation
 */
class PackageChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Package change: ${intent.action}")
        
        if (!SecureStorage.isDeviceProvisioned(context)) {
            return
        }
        
        val action = intent.action ?: return
        val packageName = intent.data?.schemeSpecificPart ?: return

        when (action) {
            Intent.ACTION_PACKAGE_REMOVED,
            Intent.ACTION_PACKAGE_FULLY_REMOVED -> {
                handlePackageRemoved(context, packageName)
            }
        }
    }

    private fun handlePackageRemoved(context: Context, packageName: String) {
        // Check if our app is being uninstalled
        if (packageName == context.packageName) {
            Log.e(TAG, "CRITICAL: App uninstall attempted!")
            
            // Immediate lock
            LockManager.lockDevice(context)
            
            // Send alert to retailer
            sendUninstallAlert(context, packageName)
            
            // Note: As Device Owner app, uninstall should be blocked by Android system
        }
    }

    private fun sendUninstallAlert(context: Context, packageName: String) {
        val customerData = SecureStorage.getCustomerData(context) ?: return
        
        try {
            val smsManager = android.telephony.SmsManager.getDefault()
            val message = """
                🚨 UNINSTALL ATTEMPT BLOCKED
                Device: ${customerData.deviceImei}
                Customer: ${customerData.customerName}
                Phone: ${customerData.customerPhone}
                Event: App uninstall attempted
                Time: ${java.util.Date()}
                Status: Device LOCKED, Uninstall blocked
                Action: Contact customer immediately
                Retailer: ${customerData.retailerName}
                Retailer Phone: ${customerData.retailerPhone}
            """.trimIndent()
            
            // শুধু রিটেইলারকে পাঠাও
            if (customerData.retailerPhone.isNotBlank()) {
                smsManager.sendTextMessage(
                    customerData.retailerPhone,
                    null,
                    message,
                    null,
                    null
                )
                Log.d(TAG, "Uninstall alert sent to retailer")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send uninstall alert", e)
        }
    }

    companion object {
        private const val TAG = "PackageChangeReceiver"
    }
}