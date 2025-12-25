package com.rohan.smartemilocker.receiver 

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.lock.LockManager
import com.rohan.smartemilocker.sms.SmsCommandReceiver

/**
 * Detects SIM card changes and takes action
 */
class SimChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "SIM change detected: ${intent.action}")
        
        if (!SecureStorage.isDeviceProvisioned(context)) {
            return
        }
        
        val action = intent.action ?: return
        
        when (action) {
            Intent.ACTION_SIM_STATE_CHANGED,
            "android.telephony.action.SIM_CARD_STATE_CHANGED" -> {
                handleSimChange(context)
            }
        }
    }

    private fun handleSimChange(context: Context) {
        try {
            val telephonyManager = 
                context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            
            val currentSim = telephonyManager.simSerialNumber ?: ""
            val prefs = context.getSharedPreferences("RohanEMI", Context.MODE_PRIVATE)
            val originalSim = prefs.getString("original_sim", "")
            
            if (currentSim.isNotEmpty()) {
                if (originalSim.isEmpty()) {
                    // First time, save SIM
                    prefs.edit().putString("original_sim", currentSim).apply()
                    Log.d(TAG, "Original SIM saved: $currentSim")
                } else if (currentSim != originalSim) {
                    // SIM changed - possible theft
                    Log.w(TAG, "SIM changed! Original: $originalSim, New: $currentSim")
                    
                    // Lock device immediately
                    LockManager.lockDevice(context)
                    
                    // Send alert
                    sendSimChangeAlert(context, originalSim, currentSim)
                    
                    // Update SIM record
                    prefs.edit().putString("original_sim", currentSim).apply()
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission denied for SIM check", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking SIM", e)
        }
    }

    private fun sendSimChangeAlert(context: Context, oldSim: String, newSim: String) {
        val customerData = SecureStorage.getCustomerData(context) ?: return
        
        try {
            val smsManager = android.telephony.SmsManager.getDefault()
            val message = "SIM_CHANGE_ALERT: Device ${customerData.deviceImei}. " +
                         "Customer: ${customerData.customerName}. " +
                         "Old SIM: ${oldSim.takeLast(6)}. " +
                         "New SIM: ${newSim.takeLast(6)}. " +
                         "Device locked for security."
            
            smsManager.sendTextMessage(
    customerData.retailerPhone, 
    null,
    message,
    null,
    null
)
            Log.d(TAG, "SIM change alert sent")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send SIM change alert", e)
        }
    }

    companion object {
        private const val TAG = "SimChangeReceiver"
    }
}