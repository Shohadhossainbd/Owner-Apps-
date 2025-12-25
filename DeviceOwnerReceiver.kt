package com.rohan.smartemilocker.receiver

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.app.admin.FactoryResetProtectionPolicy
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.service.DeviceMonitorService
import java.util.*

class DeviceOwnerReceiver : DeviceAdminReceiver() {

    companion object {
        private const val TAG = "DeviceOwnerReceiver"
        
        fun isRetailerDeviceOwnerActive(context: Context): Boolean {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            return dpm.isDeviceOwnerApp(context.packageName) &&
                   SecureStorage.isRetailerControlEnabled(context)
        }
        
        fun getRetailerDeviceStatus(context: Context): Map<String, Any> {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(context, DeviceOwnerReceiver::class.java)
            val customerData = SecureStorage.getCustomerData(context)
            
            return mapOf(
                "isRetailerDeviceOwner" to dpm.isDeviceOwnerApp(context.packageName),
                "retailerControlEnabled" to SecureStorage.isRetailerControlEnabled(context),
                "retailerId" to customerData?.retailerId ?: "UNKNOWN",
                "retailerName" to customerData?.retailerName ?: "Unknown Retailer",
                "isLockedByRetailer" to SecureStorage.isDeviceLocked(context),
                "retailerPoliciesApplied" to SecureStorage.areRetailerPoliciesApplied(context),
                "retailerTokenBalance" to customerData?.retailerTokenBalance ?: 0,
                "failedAttempts" to SecureStorage.getFailedAttempts(context)
            )
        }
        
        fun rebootDeviceForRetailer(context: Context): Boolean {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(context, DeviceOwnerReceiver::class.java)
            
            if (dpm.isDeviceOwnerApp(context.packageName)) {
                dpm.reboot(admin)
                SecureStorage.logRetailerEvent(context, "DEVICE_REBOOTED_BY_RETAILER", "System maintenance")
                return true
            }
            return false
        }
        
        fun factoryResetForRetailer(context: Context): Boolean {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            
            if (dpm.isDeviceOwnerApp(context.packageName)) {
                // Extreme measure - only for retailer decision
                dpm.wipeData(0)
                SecureStorage.logRetailerEvent(context, "FACTORY_RESET_BY_RETAILER", "Extreme security")
                return true
            }
            return false
        }
        
        fun checkRetailerAuthorization(context: Context, retailerId: String): Boolean {
            val customerData = SecureStorage.getCustomerData(context)
            return customerData?.retailerId == retailerId
        }
        
        fun unlockDeviceByRetailer(context: Context, retailerId: String): Boolean {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(context, DeviceOwnerReceiver::class.java)
            val customerData = SecureStorage.getCustomerData(context)
            
            // Verify retailer authorization
            if (dpm.isDeviceOwnerApp(context.packageName) && 
                customerData?.retailerId == retailerId) {
                
                // Enable keyguard temporarily
                dpm.setKeyguardDisabled(admin, false)
                
                // Note: We cannot stopLockTask here because we're not in an Activity
                // This should be called from an Activity
                
                SecureStorage.setDeviceLocked(context, false)
                
                // Log retailer unlock event
                SecureStorage.logRetailerEvent(context, "DEVICE_UNLOCKED_BY_RETAILER", retailerId)
                
                // Auto-relock after retailer-specified time (default 5 min)
                val autoRelockMinutes = 5
                Handler(Looper.getMainLooper()).postDelayed({
                    // Lock the device again
                    dpm.lockNow()
                    SecureStorage.setDeviceLocked(context, true)
                    SecureStorage.setRetailerLockEnabled(context, true)
                }, autoRelockMinutes * 60 * 1000L)
                
                return true
            }
            return false
        }
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.d(TAG, "Device Owner enabled")
        
        Toast.makeText(context, "✅ RETAILER DEVICE OWNER ACTIVATED", Toast.LENGTH_LONG).show()
        
        // Save RETAILER Device Owner status
        SecureStorage.setDeviceOwnerEnabled(context, true)
        SecureStorage.setRetailerControlEnabled(context, true)
        
        // Start monitoring service
        DeviceMonitorService.startService(context)
        
        // Apply RETAILER security policies
        applyRetailerSecurityPolicies(context)
        
        // Lock device (retailer controlled)
        lockDeviceForRetailer(context)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.d(TAG, "Device Owner disabled")
        Toast.makeText(context, "Device Owner disabled", Toast.LENGTH_SHORT).show()
    }

    // ==================== RETAILER-SPECIFIC METHODS ====================

    private fun applyRetailerSecurityPolicies(context: Context) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        if (dpm.isDeviceOwnerApp(context.packageName)) {
            try {
                // 1. PERMANENT RETAILER KIOSK MODE
                dpm.setLockTaskPackages(admin, arrayOf(context.packageName))
                
                // 2. DISABLE SYSTEM UI (retailer control)
                dpm.setKeyguardDisabled(admin, true)
                dpm.setStatusBarDisabled(admin, true)
                dpm.setScreenCaptureDisabled(admin, true)
                
                // 3. FACTORY RESET PROTECTION (retailer device)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    dpm.setFactoryResetProtectionPolicy(
                        admin,
                        FactoryResetProtectionPolicy.POLICY_BLOCK_FACTORY_RESET
                    )
                }
                
                // 4. BLOCK DEVELOPER OPTIONS (retailer security)
                try {
                    dpm.setSecureSetting(admin, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, "0")
                    dpm.setSecureSetting(admin, Settings.Global.ADB_ENABLED, "0")
                } catch (e: SecurityException) {
                    Log.w(TAG, "Cannot set secure settings: ${e.message}")
                }
                
                // 5. SET RETAILER LOCK SCREEN AS DEFAULT LAUNCHER
                setRetailerLockScreenAsLauncher(context, dpm, admin)
                
                // 6. DISABLE CAMERA (retailer policy)
                dpm.setCameraDisabled(admin, true)
                
                // 7. PASSWORD POLICY (retailer requirement)
                dpm.setPasswordMinimumLength(admin, 6)
                dpm.setPasswordQuality(admin, DevicePolicyManager.PASSWORD_QUALITY_NUMERIC_COMPLEX)
                
                // 8. SAVE RETAILER POLICIES APPLIED
                SecureStorage.setRetailerPoliciesApplied(context, true)
                
                Log.d(TAG, "Retailer security policies applied successfully")
                
            } catch (e: Exception) {
                Log.e(TAG, "Failed to apply security policies", e)
                Toast.makeText(context, "⚠️ Some security policies failed", Toast.LENGTH_SHORT).show()
            }
        } else {
            Log.w(TAG, "Not Device Owner, cannot apply policies")
            Toast.makeText(context, "❌ RETAILER DEVICE OWNER NOT ACTIVE", Toast.LENGTH_LONG).show()
        }
    }

    private fun setRetailerLockScreenAsLauncher(context: Context, dpm: DevicePolicyManager, admin: ComponentName) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
                setClassName(context.packageName, "com.rohan.smartemilocker.lock.LockScreenActivity")
            }
            
            dpm.addPersistentPreferredActivity(admin, intent, 0)
            SecureStorage.setRetailerLauncherSet(context, true)
            
            Log.d(TAG, "Lock screen set as launcher")
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set launcher", e)
        }
    }

    private fun lockDeviceForRetailer(context: Context) {
        try {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            dpm.lockNow()
            
            SecureStorage.setDeviceLocked(context, true)
            SecureStorage.setRetailerLockEnabled(context, true)
            
            // Log retailer lock event
            val customerData = SecureStorage.getCustomerData(context)
            val retailerName = customerData?.retailerName ?: "Retailer"
            SecureStorage.logRetailerEvent(context, "DEVICE_LOCKED_BY_RETAILER", retailerName)
            
            Log.d(TAG, "Device locked for retailer: $retailerName")
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to lock device", e)
        }
    }

    override fun onLockTaskModeExiting(context: Context, intent: Intent) {
        super.onLockTaskModeExiting(context, intent)
        
        // PREVENT exiting kiosk mode if retailer locked
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        if (dpm.isDeviceOwnerApp(context.packageName) && 
            SecureStorage.isDeviceLocked(context)) {
            
            Log.d(TAG, "Preventing exit from lock task mode")
            Toast.makeText(context, "⛔ Device locked by retailer", Toast.LENGTH_SHORT).show()
        }
    }

    // ==================== RETAILER SECURITY ALERTS ====================

    override fun onPasswordFailed(context: Context, intent: Intent) {
        super.onPasswordFailed(context, intent)
        Log.d(TAG, "Password failed")
        
        val failedAttempts = SecureStorage.incrementFailedAttempts(context)
        Log.d(TAG, "Failed attempts: $failedAttempts")
        
        // Security escalation - alert RETAILER
        when (failedAttempts) {
            3 -> sendRetailerSecurityAlert(context, "3 failed unlock attempts")
            5 -> disableBiometricsForRetailer(context)
            10 -> enableRetailerNuclearLock(context)
        }
    }

    override fun onPasswordSucceeded(context: Context, intent: Intent) {
        super.onPasswordSucceeded(context, intent)
        // Reset failed attempts on successful password
        SecureStorage.resetFailedAttempts(context)
        Log.d(TAG, "Password succeeded, resetting failed attempts")
    }

    private fun enableRetailerNuclearLock(context: Context) {
        try {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val customerData = SecureStorage.getCustomerData(context)
            val retailerId = customerData?.retailerId ?: "UNKNOWN_RETAILER"
            
            // 1. Change password to random
            val randomPassword = UUID.randomUUID().toString().substring(0, 12)
            dpm.resetPassword(randomPassword, 0)
            
            // 2. Permanent lock
            dpm.lockNow()
            
            // 3. Send emergency alert to RETAILER
            sendEmergencyAlertToRetailer(context, "NUCLEAR LOCK: Security breach on device")
            
            // 4. Log nuclear lock event
            SecureStorage.logRetailerEvent(context, "NUCLEAR_LOCK_ACTIVATED", retailerId)
            
            Log.d(TAG, "Nuclear lock activated for retailer: $retailerId")
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to activate nuclear lock", e)
        }
    }

    private fun sendRetailerSecurityAlert(context: Context, reason: String) {
        val customerData = SecureStorage.getCustomerData(context)
        val message = """
            🔐 RETAILER SECURITY ALERT
            Device: ${customerData?.deviceImei}
            Customer: ${customerData?.customerName}
            Retailer: ${customerData?.retailerName}
            Reason: $reason
            Time: ${Date()}
            Action: Review device security
        """.trimIndent()
        
        // Save to local storage
        SecureStorage.saveSecurityAlert(context, message)
        
        // TODO: Send to retailer via API/SMS
        // sendToRetailerApi(customerData?.retailerId, message)
        
        Log.d(TAG, "Security alert saved: $reason")
    }

    private fun sendEmergencyAlertToRetailer(context: Context, reason: String) {
        val customerData = SecureStorage.getCustomerData(context)
        val emergencyMessage = """
            🚨 EMERGENCY - RETAILER ACTION REQUIRED
            Device: ${customerData?.deviceImei}
            Customer: ${customerData?.customerName}
            Emergency: $reason
            Time: ${Date()}
            Status: Nuclear Lock Activated
            Action: Contact customer immediately
        """.trimIndent()
        
        // Save emergency alert
        SecureStorage.saveEmergencyAlert(context, emergencyMessage)
        
        // TODO: Immediate notification to retailer
        // sendImmediateAlertToRetailer(customerData?.retailerPhone, emergencyMessage)
        
        Log.d(TAG, "Emergency alert saved: $reason")
    }

    private fun disableBiometricsForRetailer(context: Context) {
        try {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(context, DeviceOwnerReceiver::class.java)
            
            dpm.setKeyguardDisabledFeatures(
                admin,
                DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT or
                DevicePolicyManager.KEYGUARD_DISABLE_FACE or
                DevicePolicyManager.KEYGUARD_DISABLE_IRIS
            )
            
            // Log biometrics disabled event
            SecureStorage.logRetailerEvent(context, "BIOMETRICS_DISABLED_BY_RETAILER", "Security escalation")
            
            Log.d(TAG, "Biometrics disabled for retailer")
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disable biometrics", e)
        }
    }

    override fun onLockTaskModeEntering(context: Context, intent: Intent, pkg: String?) {
        super.onLockTaskModeEntering(context, intent, pkg)
        Log.d(TAG, "Lock task mode entering, package: $pkg")
    }

    override fun onLockTaskModeExiting(context: Context, intent: Intent, pkg: String?) {
        super.onLockTaskModeExiting(context, intent, pkg)
        Log.d(TAG, "Lock task mode exiting, package: $pkg")
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        Log.d(TAG, "Received intent: ${intent.action}")
    }
}