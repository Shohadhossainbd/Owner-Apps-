package com.rohan.smartemilocker.provisioning

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.budiyev.android.codescanner.*
import com.rohan.smartemilocker.R
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData
import com.rohan.smartemilocker.utils.DateUtils
import java.util.*

class QrScanActivity : AppCompatActivity() {
    
    private lateinit var codeScanner: CodeScanner
    private val CAMERA_PERMISSION_REQUEST = 100
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_qr_scan)
        
        // Check camera permission
        if (checkCameraPermission()) {
            initScanner()
        } else {
            requestCameraPermission()
        }
    }
    
    private fun checkCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }
    
    private fun requestCameraPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.CAMERA),
            CAMERA_PERMISSION_REQUEST
        )
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                initScanner()
            } else {
                Toast.makeText(this, "Camera permission required", Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }
    
    private fun initScanner() {
        val scannerView = findViewById<CodeScannerView>(R.id.scanner_view)
        
        codeScanner = CodeScanner(this, scannerView).apply {
            camera = CodeScanner.CAMERA_BACK
            formats = CodeScanner.ALL_FORMATS
            autoFocusMode = AutoFocusMode.SAFE
            scanMode = ScanMode.CONTINUOUS
            isAutoFocusEnabled = true
            isFlashEnabled = false
            
            decodeCallback = DecodeCallback { result ->
                runOnUiThread {
                    onQrScanned(result.text)
                }
            }
            
            errorCallback = ErrorCallback { error ->
                runOnUiThread {
                    Toast.makeText(
                        this@QrScanActivity,
                        "Camera error: ${error.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        
        scannerView.setOnClickListener {
            codeScanner.startPreview()
        }
    }
    
    private fun onQrScanned(qrData: String) {
        try {
            // Parse QR data
            val customerData = parseQrData(qrData)
            
            // Save to SecureStorage
            SecureStorage.saveCustomerData(this, customerData)
            
            // Start Device Owner activation
            startDeviceOwnerActivation(customerData)
            
        } catch (e: Exception) {
            Toast.makeText(this, "Invalid QR code: ${e.message}", Toast.LENGTH_LONG).show()
            codeScanner.startPreview() // Restart scanner
        }
    }
    
    private fun parseQrData(qrData: String): CustomerData {
        // QR format could be JSON or key-value pairs
        // Example: retailer_id:RET001,customer_id:CUST123,device_imei:123456789012345
        
        val map = parseQrToMap(qrData)
        
        return CustomerData(
            // Customer Information
            customerId = map["customer_id"] ?: "UNKNOWN",
            customerName = map["customer_name"] ?: "Customer",
            customerPhone = map["customer_phone"] ?: "",
            customerAddress = map["customer_address"],
            
            // Device Information
            deviceImei = map["device_imei"] ?: "UNKNOWN",
            deviceModel = android.os.Build.MODEL,
            devicePrice = map["total_amount"]?.toFloatOrNull() ?: 0f,
            
            // Retailer Information
            retailerId = map["retailer_id"] ?: "UNKNOWN_RETAILER",
            retailerName = map["retailer_name"] ?: "Retailer",
            retailerPhone = map["retailer_phone"] ?: "",
            retailerAddress = map["retailer_address"],
            
            // Dealer Information
            dealerId = map["dealer_id"] ?: "PARENT_DEALER",
            dealerName = map["dealer_name"] ?: "Dealer",
            dealerPhone = map["dealer_phone"],
            
            // Payment Information
            downPayment = map["down_payment"]?.toFloatOrNull() ?: 0f,
            totalAmount = map["total_amount"]?.toFloatOrNull() ?: 0f,
            remainingAmount = (map["total_amount"]?.toFloatOrNull() ?: 0f) - 
                             (map["down_payment"]?.toFloatOrNull() ?: 0f),
            installmentType = com.rohan.smartemilocker.data.models.InstallmentType.MONTHLY,
            installmentAmount = map["installment_amount"]?.toFloatOrNull() ?: 0f,
            installmentCount = map["installment_count"]?.toIntOrNull() ?: 0,
            currentInstallment = 1,
            
            // Dates
            purchaseDate = Date(),
            firstInstallmentDate = DateUtils.addDays(Date(), 30),
            nextInstallmentDate = DateUtils.addDays(Date(), 30),
            
            // Security
            activationCode = map["activation_code"] ?: generateActivationCode(),
            secretKey = map["secret_key"] ?: generateSecretKey(),
            secretCodeHash = map["secret_code_hash"] ?: ""
        )
    }
    
    private fun parseQrToMap(qrData: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        
        // Try JSON first
        if (qrData.trim().startsWith("{")) {
            // JSON parsing (simplified)
            val json = qrData.trim().removePrefix("{").removeSuffix("}")
            json.split(",").forEach { pair ->
                val keyValue = pair.split(":", limit = 2)
                if (keyValue.size == 2) {
                    val key = keyValue[0].trim().removePrefix("\"")
                    val value = keyValue[1].trim().removeSuffix("\"")
                    map[key] = value
                }
            }
        } else {
            // Key-value pairs
            qrData.split(",").forEach { pair ->
                val keyValue = pair.split(":", limit = 2)
                if (keyValue.size == 2) {
                    map[keyValue[0].trim()] = keyValue[1].trim()
                }
            }
        }
        
        return map
    }
    
    private fun generateActivationCode(): String {
        return (100000..999999).random().toString()
    }
    
    private fun generateSecretKey(): String {
        return UUID.randomUUID().toString().substring(0, 12)
    }
    
    private fun startDeviceOwnerActivation(customerData: CustomerData) {
        val intent = Intent(this, DeviceOwnerProvisioningActivity::class.java).apply {
            putExtra("customer_data", customerData)
        }
        startActivity(intent)
        finish()
    }
    
    override fun onResume() {
        super.onResume()
        if (::codeScanner.isInitialized) {
            codeScanner.startPreview()
        }
    }
    
    override fun onPause() {
        if (::codeScanner.isInitialized) {
            codeScanner.releaseResources()
        }
        super.onPause()
    }
    
    companion object {
        private const val TAG = "QrScanActivity"
    }
}