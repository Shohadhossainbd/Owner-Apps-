package com.rohan.smartemilocker.provider

import android.content.*
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.BaseColumns
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData

class DeviceSettingsProvider : ContentProvider() {
    
    companion object {
        const val AUTHORITY = "com.rohan.smartemilocker.devicesettings"
        const val PATH_SETTINGS = "settings"
        const val PATH_CUSTOMER = "customer"
        const val PATH_STATUS = "status"
        
        val CONTENT_URI_SETTINGS = Uri.parse("content://$AUTHORITY/$PATH_SETTINGS")
        val CONTENT_URI_CUSTOMER = Uri.parse("content://$AUTHORITY/$PATH_CUSTOMER")
        val CONTENT_URI_STATUS = Uri.parse("content://$AUTHORITY/$PATH_STATUS")
        
        // Column names
        const val COLUMN_ID = BaseColumns._ID
        const val COLUMN_KEY = "key"
        const val COLUMN_VALUE = "value"
        const val COLUMN_TYPE = "type"
        
        // Setting keys
        const val KEY_DEVICE_LOCKED = "device_locked"
        const val KEY_IS_PROVISIONED = "is_provisioned"
        const val KEY_IS_DEVICE_OWNER = "is_device_owner"
        const val KEY_RETAILER_CONTROL = "retailer_control"
        const val KEY_LAST_HEARTBEAT = "last_heartbeat"
        const val KEY_LAST_UNLOCK = "last_unlock"
        const val KEY_EMERGENCY_CONTACT = "emergency_contact"
        
        // MIME types
        const val MIME_TYPE_SETTINGS = "vnd.android.cursor.dir/vnd.rohan.settings"
        const val MIME_TYPE_SETTING = "vnd.android.cursor.item/vnd.rohan.setting"
        const val MIME_TYPE_CUSTOMER = "vnd.android.cursor.dir/vnd.rohan.customer"
        const val MIME_TYPE_STATUS = "vnd.android.cursor.dir/vnd.rohan.status"
    }
    
    override fun onCreate(): Boolean {
        return true
    }
    
    override fun getType(uri: Uri): String? {
        return when (uriMatcher.match(uri)) {
            SETTINGS -> MIME_TYPE_SETTINGS
            SETTING_ID -> MIME_TYPE_SETTING
            CUSTOMER -> MIME_TYPE_CUSTOMER
            STATUS -> MIME_TYPE_STATUS
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }
    
    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor? {
        context ?: return null
        
        val cursor = MatrixCursor(projection ?: getDefaultColumns(uri))
        
        when (uriMatcher.match(uri)) {
            SETTINGS -> {
                // Return all settings
                addAllSettingsToCursor(cursor)
            }
            SETTING_ID -> {
                // Return specific setting
                val key = uri.lastPathSegment
                addSettingToCursor(cursor, key)
            }
            CUSTOMER -> {
                // Return customer data
                addCustomerDataToCursor(cursor)
            }
            STATUS -> {
                // Return device status
                addDeviceStatusToCursor(cursor)
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
        
        cursor.setNotificationUri(context.contentResolver, uri)
        return cursor
    }
    
    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        context ?: return null
        
        when (uriMatcher.match(uri)) {
            SETTINGS -> {
                val key = values?.getAsString(COLUMN_KEY)
                val value = values?.getAsString(COLUMN_VALUE)
                
                if (key != null && value != null) {
                    saveSetting(key, value)
                    context.contentResolver.notifyChange(uri, null)
                    return Uri.withAppendedPath(CONTENT_URI_SETTINGS, key)
                }
            }
            else -> throw IllegalArgumentException("Insert not supported for URI: $uri")
        }
        
        return null
    }
    
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?
    ): Int {
        context ?: return 0
        
        var count = 0
        
        when (uriMatcher.match(uri)) {
            SETTINGS -> {
                // Update all matching settings
                val key = selectionArgs?.getOrNull(0)
                val value = values?.getAsString(COLUMN_VALUE)
                
                if (key != null && value != null) {
                    saveSetting(key, value)
                    count = 1
                }
            }
            SETTING_ID -> {
                // Update specific setting
                val key = uri.lastPathSegment
                val value = values?.getAsString(COLUMN_VALUE)
                
                if (key != null && value != null) {
                    saveSetting(key, value)
                    count = 1
                }
            }
            else -> throw IllegalArgumentException("Update not supported for URI: $uri")
        }
        
        if (count > 0) {
            context.contentResolver.notifyChange(uri, null)
        }
        
        return count
    }
    
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
        // Delete not supported for security reasons
        throw UnsupportedOperationException("Delete not supported")
    }
    
    private fun getDefaultColumns(uri: Uri): Array<String> {
        return when (uriMatcher.match(uri)) {
            SETTINGS, SETTING_ID -> arrayOf(COLUMN_ID, COLUMN_KEY, COLUMN_VALUE, COLUMN_TYPE)
            CUSTOMER -> arrayOf(
                "customer_id", "customer_name", "customer_phone",
                "device_imei", "retailer_id", "retailer_name",
                "installment_amount", "next_installment_date"
            )
            STATUS -> arrayOf(
                "is_locked", "is_provisioned", "last_heartbeat",
                "battery_level", "network_status", "storage_available"
            )
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }
    
    private fun addAllSettingsToCursor(cursor: MatrixCursor) {
        val settings = listOf(
            Triple(KEY_DEVICE_LOCKED, SecureStorage.isDeviceLocked(context!!).toString(), "boolean"),
            Triple(KEY_IS_PROVISIONED, SecureStorage.isDeviceProvisioned(context!!).toString(), "boolean"),
            Triple(KEY_IS_DEVICE_OWNER, SecureStorage.isDeviceOwnerEnabled(context!!).toString(), "boolean"),
            Triple(KEY_RETAILER_CONTROL, SecureStorage.isRetailerControlEnabled(context!!).toString(), "boolean"),
            Triple(KEY_LAST_HEARTBEAT, SecureStorage.getLastHeartbeatTime(context!!).toString(), "long"),
            Triple(KEY_LAST_UNLOCK, SecureStorage.getLastUnlockTime(context!!).toString(), "long"),
            Triple(KEY_EMERGENCY_CONTACT, getEmergencyContact(), "string")
        )
        
        settings.forEachIndexed { index, (key, value, type) ->
            cursor.addRow(arrayOf(index, key, value, type))
        }
    }
    
    private fun addSettingToCursor(cursor: MatrixCursor, key: String?) {
        if (key == null) return
        
        val value = when (key) {
            KEY_DEVICE_LOCKED -> SecureStorage.isDeviceLocked(context!!).toString()
            KEY_IS_PROVISIONED -> SecureStorage.isDeviceProvisioned(context!!).toString()
            KEY_IS_DEVICE_OWNER -> SecureStorage.isDeviceOwnerEnabled(context!!).toString()
            KEY_RETAILER_CONTROL -> SecureStorage.isRetailerControlEnabled(context!!).toString()
            KEY_LAST_HEARTBEAT -> SecureStorage.getLastHeartbeatTime(context!!).toString()
            KEY_LAST_UNLOCK -> SecureStorage.getLastUnlockTime(context!!).toString()
            KEY_EMERGENCY_CONTACT -> getEmergencyContact()
            else -> null
        }
        
        if (value != null) {
            cursor.addRow(arrayOf(0, key, value, getTypeForKey(key)))
        }
    }
    
    private fun addCustomerDataToCursor(cursor: MatrixCursor) {
        val customerData = SecureStorage.getCustomerData(context!!)
        customerData?.let { data ->
            cursor.addRow(arrayOf(
                data.customerId,
                data.customerName,
                data.customerPhone,
                data.deviceImei,
                data.retailerId,
                data.retailerName,
                data.installmentAmount,
                data.nextInstallmentDate.time
            ))
        }
    }
    
    private fun addDeviceStatusToCursor(cursor: MatrixCursor) {
        // Add device status information
        cursor.addRow(arrayOf(
            SecureStorage.isDeviceLocked(context!!),
            SecureStorage.isDeviceProvisioned(context!!),
            SecureStorage.getLastHeartbeatTime(context!!),
            getBatteryLevel(),
            getNetworkStatus(),
            getAvailableStorage()
        ))
    }
    
    private fun saveSetting(key: String, value: String) {
        // Save setting to secure storage
        when (key) {
            KEY_EMERGENCY_CONTACT -> {
                // Save emergency contact
                SecureStorage.saveEmergencyContact(context!!, value)
            }
            // Add more settings as needed
        }
    }
    
    private fun getTypeForKey(key: String): String {
        return when (key) {
            KEY_DEVICE_LOCKED, KEY_IS_PROVISIONED, 
            KEY_IS_DEVICE_OWNER, KEY_RETAILER_CONTROL -> "boolean"
            KEY_LAST_HEARTBEAT, KEY_LAST_UNLOCK -> "long"
            else -> "string"
        }
    }
    
    private fun getEmergencyContact(): String {
        return SecureStorage.getEmergencyContact(context!!) ?: "Not set"
    }
    
    private fun getBatteryLevel(): Int {
        return try {
            val batteryIntent = context?.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            batteryIntent?.getIntExtra("level", -1) ?: -1
        } catch (e: Exception) {
            -1
        }
    }
    
    private fun getNetworkStatus(): String {
        val connectivityManager = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val networkInfo = connectivityManager?.activeNetworkInfo
        return networkInfo?.typeName ?: "unknown"
    }
    
    private fun getAvailableStorage(): Long {
        val path = context?.filesDir
        return path?.let {
            val stat = android.os.StatFs(it.path)
            stat.availableBlocksLong * stat.blockSizeLong
        } ?: 0L
    }
    
    // URI Matcher setup
    private val uriMatcher by lazy {
        val matcher = UriMatcher(UriMatcher.NO_MATCH)
        matcher.addURI(AUTHORITY, PATH_SETTINGS, SETTINGS)
        matcher.addURI(AUTHORITY, "$PATH_SETTINGS/#", SETTING_ID)
        matcher.addURI(AUTHORITY, PATH_CUSTOMER, CUSTOMER)
        matcher.addURI(AUTHORITY, PATH_STATUS, STATUS)
        matcher
    }
    
    companion object {
        private const val SETTINGS = 1
        private const val SETTING_ID = 2
        private const val CUSTOMER = 3
        private const val STATUS = 4
    }
}