package com.rohan.smartemilocker.utils

object Constants {
    
    // Shared Preferences
    const val PREFS_NAME = "RohanEMI"
    const val KEY_CUSTOMER_DATA = "customer_data"
    const val KEY_DEVICE_PROVISIONED = "device_provisioned"
    const val KEY_DEVICE_LOCKED = "device_locked"
    const val KEY_LAST_PAYMENT = "last_payment"
    const val KEY_NEXT_PAYMENT = "next_payment"
    const val KEY_TOTAL_PAID = "total_paid"
    const val KEY_REMAINING = "remaining"
    const val KEY_DEALER_PHONE = "dealer_phone"
    const val KEY_SECRET_CODE = "secret_code"
    
    // SMS Commands
    const val SMS_CMD_LOCK = "LOCK"
    const val SMS_CMD_UNLOCK = "UNLOCK"
    const val SMS_CMD_STATUS = "STATUS"
    const val SMS_CMD_PAYMENT = "PAYMENT"
    const val SMS_CMD_RESET = "RESET"
    
    // Notification IDs
    const val NOTIFICATION_ID_MONITOR = 1001
    const val NOTIFICATION_ID_LOCK = 1002
    const val NOTIFICATION_ID_UNLOCK = 1003
    const val NOTIFICATION_ID_PAYMENT = 1004
    
    // Request Codes
    const val REQ_ENABLE_ADMIN = 100
    const val REQ_CAMERA_PERMISSION = 101
    const val REQ_SMS_PERMISSION = 102
    
    // Time intervals
    const val CHECK_INTERVAL_HOURS = 6L
    const val LOCK_GRACE_DAYS = 3
    const val PAYMENT_VERIFICATION_HOURS = 24L
    
    // Encryption
    const val ENCRYPTION_ALGORITHM = "AES/GCM/NoPadding"
    const val ENCRYPTION_KEY_SIZE = 256
    const val IV_SIZE = 12
    
    // QR Code
    const val QR_VERSION = "1.0"
    const val QR_TYPE_EMI = "EMI_SETUP"
    
    // URLs (if using backend)
    const val BASE_URL = "https://api.rohanemi.com/" // Change to your server
    const val ENDPOINT_VERIFY_PAYMENT = "verify-payment"
    const val ENDPOINT_SEND_ALERT = "send-alert"
    const val ENDPOINT_GET_STATUS = "get-status"
}
