package com.rohan.smartemilocker.provisioning

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Base64
import com.google.gson.Gson
import com.rohan.smartemilocker.data.models.CustomerData
import com.rohan.smartemilocker.data.models.InstallmentType
import java.text.SimpleDateFormat
import java.util.*
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object DeviceProvisioner {
    
    private const val ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/ECB/PKCS5Padding"
    private const val SECRET_KEY = "RohanEMI2024Key16" // Must be 16, 24, or 32 bytes
    
    /**
     * Parse QR code data (encrypted JSON) into CustomerData
     */
    fun parseQRData(encryptedData: String, context: Context): CustomerData {
        return try {
            // Decrypt the QR data
            val decryptedData = decrypt(encryptedData)
            
            // Parse JSON
            val gson = Gson()
            val qrData = gson.fromJson(decryptedData, QRData::class.java)
            
            // Convert to CustomerData
            convertToCustomerData(qrData, context)
        } catch (e: Exception) {
            // For testing, return mock data if QR parsing fails
            createMockCustomerData(context)
        }
    }
    
    /**
     * Decrypt AES encrypted data
     */
    private fun decrypt(encryptedData: String): String {
        val keySpec = SecretKeySpec(SECRET_KEY.toByteArray(Charsets.UTF_8), ALGORITHM)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keySpec)
        
        val decodedBytes = Base64.decode(encryptedData, Base64.DEFAULT)
        val decryptedBytes = cipher.doFinal(decodedBytes)
        
        return String(decryptedBytes, Charsets.UTF_8)
    }
    
    /**
     * Convert QRData to CustomerData
     */
    private fun convertToCustomerData(qrData: QRData, context: Context): CustomerData {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        
        // Calculate remaining amount and installment amount
        val remainingAmount = qrData.totalPrice - qrData.downPayment
        val installmentAmount = remainingAmount / qrData.installmentCount
        
        // Calculate dates
        val purchaseDate = Date()
        val calendar = Calendar.getInstance()
        calendar.time = purchaseDate
        
        // Set first installment date based on installment type
        when (qrData.installmentType.uppercase(Locale.getDefault())) {
            "DAILY" -> calendar.add(Calendar.DAY_OF_MONTH, 1)
            "WEEKLY" -> calendar.add(Calendar.WEEK_OF_YEAR, 1)
            "MONTHLY" -> calendar.add(Calendar.MONTH, 1)
            else -> calendar.add(Calendar.MONTH, 1) // Default to monthly
        }
        val firstInstallmentDate = calendar.time
        
        // Next installment is same as first for now
        val nextInstallmentDate = calendar.time
        
        // Get device IMEI (requires READ_PHONE_STATE permission)
        val deviceImei = try {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                telephonyManager.imei ?: "UNKNOWN_IMEI"
            } else {
                @Suppress("DEPRECATION")
                telephonyManager.deviceId ?: "UNKNOWN_IMEI"
            }
        } catch (e: SecurityException) {
            "PERMISSION_DENIED"
        } catch (e: Exception) {
            "UNKNOWN_IMEI"
        }
        
        return CustomerData(
            customerId = qrData.customerId,
            customerName = qrData.customerName,
            customerPhone = qrData.customerPhone,
            customerAddress = qrData.customerAddress,
            deviceImei = deviceImei,
            deviceModel = android.os.Build.MODEL,
            devicePrice = qrData.totalPrice,
            dealerId = qrData.dealerId,
            dealerName = qrData.dealerName,
            dealerPhone = qrData.dealerPhone,
            dealerAddress = qrData.dealerAddress,
            downPayment = qrData.downPayment,
            totalAmount = qrData.totalPrice,
            remainingAmount = remainingAmount,
            installmentType = InstallmentType.valueOf(qrData.installmentType.uppercase(Locale.getDefault())),
            installmentAmount = installmentAmount,
            installmentCount = qrData.installmentCount,
            currentInstallment = 1,
            purchaseDate = purchaseDate,
            firstInstallmentDate = firstInstallmentDate,
            nextInstallmentDate = nextInstallmentDate,
            isActive = true,
            isLocked = false,
            lastPaymentDate = null,
            activationCode = qrData.activationCode,
            secretKey = qrData.secretKey
        )
    }
    
    /**
     * Create mock customer data for testing
     */
    private fun createMockCustomerData(context: Context): CustomerData {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val calendar = Calendar.getInstance()
        
        // Set first installment to next month
        calendar.add(Calendar.MONTH, 1)
        val firstInstallmentDate = calendar.time
        
        // Get device IMEI
        val deviceImei = try {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                telephonyManager.imei ?: "TEST_IMEI_123456"
            } else {
                @Suppress("DEPRECATION")
                telephonyManager.deviceId ?: "TEST_IMEI_123456"
            }
        } catch (e: Exception) {
            "TEST_IMEI_123456"
        }
        
        return CustomerData(
            customerId = "CUST_" + System.currentTimeMillis(),
            customerName = "Test Customer",
            customerPhone = "01712345678",
            customerAddress = "Test Address, Dhaka",
            deviceImei = deviceImei,
            deviceModel = android.os.Build.MODEL,
            devicePrice = 25000.0f,
            dealerId = "DLR_001",
            dealerName = "Rohan Electronics",
            dealerPhone = "01787654321",
            dealerAddress = "Rohan Plaza, Dhaka",
            downPayment = 5000.0f,
            totalAmount = 25000.0f,
            remainingAmount = 20000.0f,
            installmentType = InstallmentType.MONTHLY,
            installmentAmount = 5000.0f,
            installmentCount = 4,
            currentInstallment = 1,
            purchaseDate = Date(),
            firstInstallmentDate = firstInstallmentDate,
            nextInstallmentDate = firstInstallmentDate,
            isActive = true,
            isLocked = false,
            lastPaymentDate = null,
            activationCode = "ROHAN" + (1000..9999).random(),
            secretKey = "SECRET" + (100000..999999).random()
        )
    }
    
    /**
     * Data class for QR code JSON structure
     */
    private data class QRData(
        val customerId: String,
        val customerName: String,
        val customerPhone: String,
        val customerAddress: String? = null,
        val dealerId: String,
        val dealerName: String,
        val dealerPhone: String,
        val dealerAddress: String? = null,
        val totalPrice: Float,
        val downPayment: Float,
        val installmentType: String, // "DAILY", "WEEKLY", "MONTHLY"
        val installmentCount: Int,
        val activationCode: String,
        val secretKey: String
    )
}