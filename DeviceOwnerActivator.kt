package com.rohan.smartemilocker.provisioning

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import com.rohan.smartemilocker.receiver.DeviceOwnerReceiver

object DeviceOwnerActivator {
    
    /**
     * Check if Device Admin is enabled
     */
    fun isDeviceAdminEnabled(context: Context): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        return devicePolicyManager.isAdminActive(adminComponent)
    }
    
    /**
     * Check if Device Owner is enabled
     */
    fun isDeviceOwnerEnabled(context: Context): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return devicePolicyManager.isDeviceOwnerApp(context.packageName)
    }
    
    /**
     * Request Device Admin activation (simplified version)
     * Returns true if already active, false if needs to be requested
     */
    fun requestDeviceAdmin(activity: Activity): Boolean {
        val devicePolicyManager = 
            activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(activity, DeviceOwnerReceiver::class.java)
        
        // Check if already activated
        if (devicePolicyManager.isAdminActive(adminComponent)) {
            return true
        }
        
        // Request Device Admin activation
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
        intent.putExtra(
            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
            """
            Rohan Smart EMI Locker needs Device Administrator permission to:
            
            1. Lock device when EMI payments are overdue
            2. Enable kiosk mode for security
            3. Receive remote lock/unlock commands
            
            This is required for the EMI financing system to work properly.
            """.trimIndent()
        )
        
        activity.startActivity(intent)
        return false  // Not activated yet, user needs to approve
    }
    
    /**
     * Handle activity result from Device Admin request
     */
    fun handleActivityResult(requestCode: Int, resultCode: Int, context: Context): Boolean {
        // For standard Device Admin, we check if it's enabled
        return isDeviceAdminEnabled(context)
    }
    
    /**
     * Lock device (requires Device Admin)
     */
    fun lockDevice(context: Context): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        return if (devicePolicyManager.isAdminActive(adminComponent)) {
            devicePolicyManager.lockNow()
            true
        } else {
            false
        }
    }
    
    /**
     * Unlock device (this doesn't actually unlock, just stops kiosk mode)
     * Note: Device Admin cannot programmatically unlock, only lock
     */
    fun unlockDevice(context: Context) {
        // Device Admin cannot unlock device programmatically
        // This would stop any lock task mode if active
        val activity = context as? Activity
        activity?.stopLockTask()
    }
    
    /**
     * Remove Device Admin (for testing/reset)
     */
    fun removeDeviceAdmin(context: Context): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        return if (devicePolicyManager.isAdminActive(adminComponent)) {
            devicePolicyManager.removeActiveAdmin(adminComponent)
            true
        } else {
            false
        }
    }
    
    /**
     * Set password policies (if Device Admin is active)
     */
    fun setPasswordPolicy(context: Context): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        return if (devicePolicyManager.isAdminActive(adminComponent)) {
            try {
                // Set minimum password length
                devicePolicyManager.setPasswordMinimumLength(adminComponent, 4)
                
                // Set password quality
                devicePolicyManager.setPasswordQuality(
                    adminComponent, 
                    DevicePolicyManager.PASSWORD_QUALITY_NUMERIC
                )
                
                // Set password expiration (90 days)
                devicePolicyManager.setPasswordExpirationTimeout(adminComponent, 90L * 24 * 60 * 60 * 1000)
                
                true
            } catch (e: Exception) {
                false
            }
        } else {
            false
        }
    }
    
    /**
     * Disable camera (if Device Admin is active)
     */
    fun disableCamera(context: Context): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        return if (devicePolicyManager.isAdminActive(adminComponent)) {
            try {
                devicePolicyManager.setCameraDisabled(adminComponent, true)
                true
            } catch (e: Exception) {
                false
            }
        } else {
            false
        }
    }
    
    /**
     * Enable camera (if Device Admin is active)
     */
    fun enableCamera(context: Context): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        return if (devicePolicyManager.isAdminActive(adminComponent)) {
            try {
                devicePolicyManager.setCameraDisabled(adminComponent, false)
                true
            } catch (e: Exception) {
                false
            }
        } else {
            false
        }
    }
    
    /**
     * Reset password (requires Device Admin)
     */
    fun resetPassword(context: Context, password: String): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        return if (devicePolicyManager.isAdminActive(adminComponent)) {
            try {
                devicePolicyManager.resetPassword(password, 0)
                true
            } catch (e: Exception) {
                false
            }
        } else {
            false
        }
    }
    
    /**
     * Wipe device (factory reset - DANGEROUS, requires Device Owner)
     */
    fun wipeDevice(context: Context): Boolean {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        
        return if (devicePolicyManager.isDeviceOwnerApp(context.packageName)) {
            try {
                devicePolicyManager.wipeData(0)
                true
            } catch (e: Exception) {
                false
            }
        } else {
            false
        }
    }
    
    /**
     * Get Device Admin policies status
     */
    fun getStatus(context: Context): Map<String, Boolean> {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        val isAdminActive = devicePolicyManager.isAdminActive(adminComponent)
        val isDeviceOwner = devicePolicyManager.isDeviceOwnerApp(context.packageName)
        
        return mapOf(
            "isAdminActive" to isAdminActive,
            "isDeviceOwner" to isDeviceOwner,
            "cameraDisabled" to if (isAdminActive) devicePolicyManager.getCameraDisabled(adminComponent) else false,
            "passwordActive" to if (isAdminActive) devicePolicyManager.isActivePasswordSufficient() else false
        )
    }
}