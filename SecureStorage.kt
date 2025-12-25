package com.rohan.smartemilocker.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import com.rohan.smartemilocker.data.models.CustomerData
import java.util.*

object SecureStorage {

    private const val PREFS_NAME = "rohan_emi_secure"
    private const val KEY_CUSTOMER_DATA = "customer_data"
    private const val KEY_DEVICE_PROVISIONED = "device_provisioned"
    private const val KEY_DEVICE_OWNER_ENABLED = "device_owner_enabled"
    private const val KEY_RETAILER_CONTROL_ENABLED = "retailer_control_enabled"
    private const val KEY_LOCK_STATUS = "lock_status"
    private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
    private const val KEY_LAST_PASSWORD_CHANGE = "last_password_change"
    private const val KEY_RETAILER_POLICIES_APPLIED = "retailer_policies_applied"
    private const val KEY_RETAILER_LAUNCHER_SET = "retailer_launcher_set"
    private const val KEY_RETAILER_LOCK_ENABLED = "retailer_lock_enabled"
    private const val KEY_SECURITY_ALERTS = "security_alerts"
    private const val KEY_EMERGENCY_ALERTS = "emergency_alerts"
    private const val KEY_RETAILER_LOGS = "retailer_logs"
    private const val KEY_LAST_SYNC_TIME = "last_sync_time"

    private lateinit var encryptedPrefs: SharedPreferences
    private val gson = Gson()

    fun initialize(context: Context) {
        if (!::encryptedPrefs.isInitialized) {
            try {
                // Create master key
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()

                // Initialize encrypted preferences
                encryptedPrefs = EncryptedSharedPreferences.create(
                    context,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                // Fallback to regular preferences (less secure)
                encryptedPrefs = context.getSharedPreferences("${PREFS_NAME}_fallback", Context.MODE_PRIVATE)
            }
        }
    }

    // ==================== CUSTOMER DATA ====================
    
    fun saveCustomerData(context: Context, customerData: CustomerData) {
        initialize(context)
        val json = gson.toJson(customerData)
        
        encryptedPrefs.edit()
            .putString(KEY_CUSTOMER_DATA, json)
            .apply()
    }

    fun getCustomerData(context: Context): CustomerData? {
        initialize(context)
        val json = encryptedPrefs.getString(KEY_CUSTOMER_DATA, null) ?: return null
        
        return try {
            gson.fromJson(json, CustomerData::class.java)
        } catch (e: Exception) {
            null
        }
    }

    // ==================== DEVICE STATUS ====================
    
    fun setDeviceProvisioned(context: Context, provisioned: Boolean) {
        initialize(context)
        encryptedPrefs.edit()
            .putBoolean(KEY_DEVICE_PROVISIONED, provisioned)
            .apply()
    }

    fun isDeviceProvisioned(context: Context): Boolean {
        initialize(context)
        return encryptedPrefs.getBoolean(KEY_DEVICE_PROVISIONED, false)
    }

    fun setDeviceOwnerEnabled(context: Context, enabled: Boolean) {
        initialize(context)
        encryptedPrefs.edit()
            .putBoolean(KEY_DEVICE_OWNER_ENABLED, enabled)
            .apply()
    }

    fun isDeviceOwnerEnabled(context: Context): Boolean {
        initialize(context)
        return encryptedPrefs.getBoolean(KEY_DEVICE_OWNER_ENABLED, false)
    }

    fun setDeviceLocked(context: Context, locked: Boolean) {
        initialize(context)
        encryptedPrefs.edit()
            .putBoolean(KEY_LOCK_STATUS, locked)
            .apply()
    }

    fun isDeviceLocked(context: Context): Boolean {
        initialize(context)
        return encryptedPrefs.getBoolean(KEY_LOCK_STATUS, false)
    }

    // ==================== RETAILER SPECIFIC ====================
    
    fun setRetailerControlEnabled(context: Context, enabled: Boolean) {
        initialize(context)
        encryptedPrefs.edit()
            .putBoolean(KEY_RETAILER_CONTROL_ENABLED, enabled)
            .apply()
    }

    fun isRetailerControlEnabled(context: Context): Boolean {
        initialize(context)
        return encryptedPrefs.getBoolean(KEY_RETAILER_CONTROL_ENABLED, false)
    }

    fun setRetailerPoliciesApplied(context: Context, applied: Boolean) {
        initialize(context)
        encryptedPrefs.edit()
            .putBoolean(KEY_RETAILER_POLICIES_APPLIED, applied)
            .apply()
    }

    fun areRetailerPoliciesApplied(context: Context): Boolean {
        initialize(context)
        return encryptedPrefs.getBoolean(KEY_RETAILER_POLICIES_APPLIED, false)
    }

    fun setRetailerLauncherSet(context: Context, set: Boolean) {
        initialize(context)
        encryptedPrefs.edit()
            .putBoolean(KEY_RETAILER_LAUNCHER_SET, set)
            .apply()
    }

    fun isRetailerLauncherSet(context: Context): Boolean {
        initialize(context)
        return encryptedPrefs.getBoolean(KEY_RETAILER_LAUNCHER_SET, false)
    }

    fun setRetailerLockEnabled(context: Context, enabled: Boolean) {
        initialize(context)
        encryptedPrefs.edit()
            .putBoolean(KEY_RETAILER_LOCK_ENABLED, enabled)
            .apply()
    }

    fun isRetailerLockEnabled(context: Context): Boolean {
        initialize(context)
        return encryptedPrefs.getBoolean(KEY_RETAILER_LOCK_ENABLED, false)
    }

    // ==================== SECURITY & ALERTS ====================
    
    fun setLastPasswordChange(context: Context, timestamp: Long) {
        initialize(context)
        encryptedPrefs.edit()
            .putLong(KEY_LAST_PASSWORD_CHANGE, timestamp)
            .apply()
    }

    fun getLastPasswordChange(context: Context): Long {
        initialize(context)
        return encryptedPrefs.getLong(KEY_LAST_PASSWORD_CHANGE, 0)
    }

    fun incrementFailedAttempts(context: Context): Int {
        initialize(context)
        val current = encryptedPrefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        encryptedPrefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, current)
            .apply()
        return current
    }

    fun getFailedAttempts(context: Context): Int {
        initialize(context)
        return encryptedPrefs.getInt(KEY_FAILED_ATTEMPTS, 0)
    }

    fun resetFailedAttempts(context: Context) {
        initialize(context)
        encryptedPrefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .apply()
    }

    fun saveSecurityAlert(context: Context, message: String) {
        initialize(context)
        val existing = getSecurityAlerts(context)
        val newAlerts = existing + "\n---\n${Date()}: $message"
        
        encryptedPrefs.edit()
            .putString(KEY_SECURITY_ALERTS, newAlerts)
            .apply()
    }

    fun getSecurityAlerts(context: Context): String {
        initialize(context)
        return encryptedPrefs.getString(KEY_SECURITY_ALERTS, "") ?: ""
    }

    fun saveEmergencyAlert(context: Context, message: String) {
        initialize(context)
        val existing = getEmergencyAlerts(context)
        val newAlerts = existing + "\n🚨 ${Date()}: $message"
        
        encryptedPrefs.edit()
            .putString(KEY_EMERGENCY_ALERTS, newAlerts)
            .apply()
    }

    fun getEmergencyAlerts(context: Context): String {
        initialize(context)
        return encryptedPrefs.getString(KEY_EMERGENCY_ALERTS, "") ?: ""
    }

    // ==================== RETAILER LOGGING ====================
    
    fun logRetailerEvent(context: Context, event: String, details: String) {
        initialize(context)
        val timestamp = System.currentTimeMillis()
        val logEntry = "$timestamp | $event | $details"
        
        val existingLogs = getRetailerLogs(context)
        val newLogs = if (existingLogs.isEmpty()) {
            logEntry
        } else {
            "$existingLogs\n$logEntry"
        }
        
        // Keep only last 1000 lines
        val logsList = newLogs.split("\n")
        val trimmedLogs = if (logsList.size > 1000) {
            logsList.takeLast(1000).joinToString("\n")
        } else {
            newLogs
        }
        
        encryptedPrefs.edit()
            .putString(KEY_RETAILER_LOGS, trimmedLogs)
            .apply()
    }

    fun getRetailerLogs(context: Context): String {
        initialize(context)
        return encryptedPrefs.getString(KEY_RETAILER_LOGS, "") ?: ""
    }

    // ==================== PAYMENT & SYNC ====================
    
    fun updatePaymentStatus(context: Context, amountPaid: Double, nextDueDate: Date) {
        val customerData = getCustomerData(context) ?: return
        
        // Update customer data with payment
        // Note: You need to add these fields to CustomerData model
        // val updatedData = customerData.copy(
        //     paidAmount = customerData.paidAmount + amountPaid,
        //     nextInstallmentDate = nextDueDate
        // )
        // saveCustomerData(context, updatedData)
        
        // Save payment record separately
        savePaymentRecord(context, amountPaid, nextDueDate)
    }

    private fun savePaymentRecord(context: Context, amount: Double, dueDate: Date) {
        initialize(context)
        val paymentPrefs = context.getSharedPreferences("payment_history", Context.MODE_PRIVATE)
        val record = """
            Date: ${Date()}
            Amount: ₹$amount
            Next Due: $dueDate
            Retailer: ${getCustomerData(context)?.retailerName ?: "Unknown"}
        """.trimIndent()
        
        paymentPrefs.edit()
            .putString("payment_${System.currentTimeMillis()}", record)
            .apply()
    }

    fun getPaymentHistory(context: Context): List<String> {
        val paymentPrefs = context.getSharedPreferences("payment_history", Context.MODE_PRIVATE)
        val allEntries = paymentPrefs.all
        
        return allEntries.entries
            .filter { it.key.startsWith("payment_") }
            .map { it.value.toString() }
            .sortedDescending()
    }

    // ==================== SYNC & UTILITY ====================
    
    fun setLastSyncTime(context: Context, timestamp: Long) {
        initialize(context)
        encryptedPrefs.edit()
            .putLong(KEY_LAST_SYNC_TIME, timestamp)
            .apply()
    }

    fun getLastSyncTime(context: Context): Long {
        initialize(context)
        return encryptedPrefs.getLong(KEY_LAST_SYNC_TIME, 0)
    }

    fun clearAllData(context: Context) {
        initialize(context)
        encryptedPrefs.edit().clear().apply()
        
        // Clear payment history
        val paymentPrefs = context.getSharedPreferences("payment_history", Context.MODE_PRIVATE)
        paymentPrefs.edit().clear().apply()
        
        // Clear any other shared prefs
        context.getSharedPreferences("RohanEMI", Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    // ==================== TOKEN MANAGEMENT (Future) ====================
    
    fun getRetailerTokenBalance(context: Context): Int {
        val customerData = getCustomerData(context)
        return customerData?.retailerTokenBalance ?: 0
    }

    fun deductRetailerToken(context: Context): Boolean {
        val customerData = getCustomerData(context) ?: return false
        
        if (customerData.retailerTokenBalance > 0) {
            // Update token balance (you need to add mutable field to CustomerData)
            // val updatedData = customerData.copy(
            //     retailerTokenBalance = customerData.retailerTokenBalance - 1
            // )
            // saveCustomerData(context, updatedData)
            return true
        }
        return false
    }
}