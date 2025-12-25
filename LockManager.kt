package com.rohan.smartemilocker.lock

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData
import com.rohan.smartemilocker.receiver.DeviceOwnerReceiver
import com.rohan.smartemilocker.utils.DateUtils
import java.util.*

/**
 * Manages device lock/unlock operations
 */
object LockManager {

    fun lockDevice(context: Context) {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        if (devicePolicyManager.isAdminActive(adminComponent)) {
            // Lock the device
            devicePolicyManager.lockNow()
            
            // Save lock state
            SecureStorage.setDeviceLocked(context, true)
            
            // Start lock screen activity
            val intent = Intent(context, LockScreenActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            
            // Send lock notification
            sendLockNotification(context)
        }
    }

    fun unlockDevice(context: Context) {
        val devicePolicyManager = 
            context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, DeviceOwnerReceiver::class.java)
        
        if (devicePolicyManager.isAdminActive(adminComponent)) {
            // Exit lock task mode
            val activity = context as? android.app.Activity
            activity?.stopLockTask()
            
            // Re-enable keyguard
            devicePolicyManager.setKeyguardDisabled(adminComponent, false)
            
            // Re-enable camera
            devicePolicyManager.setCameraDisabled(adminComponent, false)
            
            // Save unlock state
            SecureStorage.setDeviceLocked(context, false)
            
            // Finish lock screen activity
            activity?.finish()
            
            // Send unlock notification
            sendUnlockNotification(context)
        }
    }

    fun shouldDeviceBeLocked(context: Context): Boolean {
        val customerData = SecureStorage.getCustomerData(context) ?: return false
        
        // Check if payment is overdue
        if (customerData.shouldLockDevice()) {
            return true
        }
        
        // Check manual lock status
        if (SecureStorage.isDeviceLocked(context)) {
            return true
        }
        
        return false
    }

    fun isDeviceLocked(context: Context): Boolean {
        return SecureStorage.isDeviceLocked(context)
    }

    fun checkAndLockIfDue(context: Context) {
        if (shouldDeviceBeLocked(context) && !isDeviceLocked(context)) {
            lockDevice(context)
        } else if (!shouldDeviceBeLocked(context) && isDeviceLocked(context)) {
            unlockDevice(context)
        }
    }

    fun getLockStatusMessage(context: Context): String {
        val customerData = SecureStorage.getCustomerData(context) ?: return "Not provisioned"
        
        return if (shouldDeviceBeLocked(context)) {
            val overdueDays = calculateOverdueDays(customerData.nextInstallmentDate)
            val dueAmount = customerData.getTotalDue()
            "Device LOCKED. Overdue: $overdueDays days. Due: ₹$dueAmount"
        } else {
            val nextDue = DateUtils.formatDate(customerData.nextInstallmentDate)
            "Device UNLOCKED. Next payment: $nextDue"
        }
    }

    private fun calculateOverdueDays(nextDueDate: Date): Int {
        val now = Calendar.getInstance().time
        val diff = now.time - nextDueDate.time
        return (diff / (1000 * 60 * 60 * 24)).toInt().coerceAtLeast(0)
    }

    private fun sendLockNotification(context: Context) {
        val customerData = SecureStorage.getCustomerData(context) ?: return
        
        val notificationManager = 
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        
        val builder = NotificationCompat.Builder(context, "emi_commands")
            .setContentTitle("Device Locked")
            .setContentText("Payment overdue. Due: ₹${customerData.getTotalDue()}")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        
        notificationManager.notify(1002, builder.build())
    }

    private fun sendUnlockNotification(context: Context) {
        val notificationManager = 
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        
        val builder = NotificationCompat.Builder(context, "emi_commands")
            .setContentTitle("Device Unlocked")
            .setContentText("Payment received. Device unlocked.")
            .setSmallIcon(android.R.drawable.ic_lock_open)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        
        notificationManager.notify(1003, builder.build())
    }
}