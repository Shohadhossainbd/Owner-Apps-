package com.rohan.smartemilocker.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.lock.LockManager

/**
 * STRICT MODE: Blocks ALL computer USB connections immediately
 * চার্জার কাজ করবে, কিন্তু কম্পিউটার USB একদমই কাজ করবে না
 */
class UsbConnectionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "USB/Power event: ${intent.action}")
        
        if (!SecureStorage.isDeviceProvisioned(context)) {
            return
        }
        
        val action = intent.action ?: return
        
        when (action) {
            // ========== COMPUTER USB DETECTED ==========
            UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                handleComputerUsbDetected(context, intent)
            }
            
            UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                Log.d(TAG, "Computer USB disconnected")
            }
            
            // ========== CHARGER ONLY ==========
            Intent.ACTION_POWER_CONNECTED -> {
                Log.i(TAG, "Charger connected - ALLOWED")
                // চার্জার লাগালে কোন সমস্যা নাই
            }
            
            Intent.ACTION_POWER_DISCONNECTED -> {
                Log.d(TAG, "Charger disconnected")
            }
        }
    }

    private fun handleComputerUsbDetected(context: Context, intent: Intent) {
        Log.e(TAG, "🚨 COMPUTER USB DETECTED! IMMEDIATE ACTION REQUIRED")
        
        // ==================== STEP 1: IMMEDIATE LOCK ====================
        LockManager.lockDevice(context)
        
        // ==================== STEP 2: BLOCK USB DEBUGGING ====================
        blockUsbDebugging(context)
        
        // ==================== STEP 3: DISABLE USB DATA TRANSFER ====================
        disableUsbDataTransfer(context)
        
        // ==================== STEP 4: SEND EMERGENCY ALERT ====================
        val customerData = SecureStorage.getCustomerData(context)
        if (customerData != null) {
            sendEmergencyUsbAlert(context, customerData)
        }
        
        // ==================== STEP 5: LOG THE ATTEMPT ====================
        SecureStorage.logRetailerEvent(
            context, 
            "COMPUTER_USB_BLOCKED", 
            "Device attempted to connect to computer for flashing"
        )
        
        // ==================== STEP 6: PREVENT FURTHER USB CONNECTIONS ====================
        disableUsbPermanently(context)
    }
    
    private fun blockUsbDebugging(context: Context) {
        try {
            // System level USB debugging block
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                Settings.Global.putString(
                    context.contentResolver,
                    Settings.Global.ADB_ENABLED,
                    "0"
                )
                Log.d(TAG, "USB debugging disabled at system level")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disable USB debugging", e)
        }
    }
    
    private fun disableUsbDataTransfer(context: Context) {
        try {
            // MTP/PTP disable (file transfer)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                Settings.Global.putString(
                    context.contentResolver,
                    Settings.Global.USB_MASS_STORAGE_ENABLED,
                    "0"
                )
                Log.d(TAG, "USB mass storage disabled")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disable USB mass storage", e)
        }
    }
    
    private fun disableUsbPermanently(context: Context) {
        try {
            // Device Owner দিয়ে permanent USB restriction
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) 
                    as android.app.admin.DevicePolicyManager
            val admin = android.content.ComponentName(
                context, 
                com.rohan.smartemilocker.receiver.DeviceOwnerReceiver::class.java
            )
            
            if (dpm.isDeviceOwnerApp(context.packageName)) {
                // USB debugging বন্ধ
                dpm.setSecureSetting(
                    admin,
                    Settings.Global.ADB_ENABLED,
                    "0"
                )
                
                // Developer options বন্ধ
                dpm.setSecureSetting(
                    admin,
                    Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                    "0"
                )
                
                Log.d(TAG, "Device Owner: USB permanently disabled")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set USB restrictions", e)
        }
    }

    private fun sendEmergencyUsbAlert(context: Context, 
                                      customerData: com.rohan.smartemilocker.data.models.CustomerData) {
        try {
            val smsManager = android.telephony.SmsManager.getDefault()
            val emergencyMessage = """
                🚨 EMERGENCY - FLASHING ATTEMPT BLOCKED
                Device: ${customerData.deviceImei}
                Customer: ${customerData.customerName}
                Phone: ${customerData.customerPhone}
                Location: Device attempted to connect to computer
                Time: ${java.util.Date()}
                Status: Device LOCKED, USB BLOCKED
                Action: Contact customer immediately
                Retailer: ${customerData.retailerName}
                Retailer Phone: ${customerData.retailerPhone}
            """.trimIndent()
            
            // ✅ শুধু রিটেইলারকে পাঠাও (ডিলারকে নয়)
            if (customerData.retailerPhone.isNotBlank()) {
                smsManager.sendTextMessage(
                    customerData.retailerPhone,
                    null,
                    emergencyMessage,
                    null,
                    null
                )
                Log.d(TAG, "Emergency USB alert sent to retailer")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send emergency USB alert", e)
        }
    }

    companion object {
        private const val TAG = "UsbConnectionReceiver"
        
        /**
         * Check if USB debugging is currently enabled
         */
        fun isUsbDebuggingEnabled(context: Context): Boolean {
            return try {
                Settings.Global.getInt(
                    context.contentResolver,
                    Settings.Global.ADB_ENABLED,
                    0
                ) == 1
            } catch (e: Exception) {
                false
            }
        }
    }
}