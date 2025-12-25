package com.rohan.smartemilocker.provisioning

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.rohan.smartemilocker.R
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData
import com.rohan.smartemilocker.lock.LockScreenActivity
import com.rohan.smartemilocker.receiver.DeviceOwnerReceiver  // ✅ সঠিক import
import java.util.Date

class DeviceOwnerProvisioningActivity : AppCompatActivity() {
    
    companion object {
        const val PROVISIONING_REQUEST_CODE = 1001
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_provisioning)
        
        // Check if already Device Owner
        val devicePolicyManager = getSystemService(DevicePolicyManager::class.java)
        if (devicePolicyManager.isDeviceOwnerApp(packageName)) {
            startLockScreen()
            return
        }
        
        // Show legal agreement immediately
        showRetailerLegalAgreement()
    }
    
    private fun showRetailerLegalAgreement() {
        AlertDialog.Builder(this)
            .setTitle("⚠️ RETAILER DEVICE OWNER AGREEMENT")
            .setMessage("""
                ROHAN SMART EMI LOCKER - DEVICE OWNER ACTIVATION
                
                🔒 DEVICE CONTROL ASSIGNMENT:
                • This device will be controlled by RETAILER only
                • Retailer can lock/unlock device remotely
                • Retailer monitors payment status
                • Retailer receives security alerts
                
                📋 RETAILER-SPECIFIC TERMS:
                1. Device control assigned to: [RETAILER_NAME]
                2. Retailer ID: [RETAILER_ID]
                3. Retailer Contact: [RETAILER_PHONE]
                4. Token Balance: [TOKEN_COUNT] tokens
                
                🚫 PERMANENT RESTRICTIONS:
                ✅ App cannot be uninstalled
                ✅ Factory reset will not remove app
                ✅ USB flashing blocked
                ✅ Only retailer can unlock device
                
                By clicking "I AGREE", you authorize [RETAILER_NAME]
                as the sole controller of this device.
            """.trimIndent())
            .setPositiveButton("✅ I AGREE - RETAILER CONTROL") { _, _ ->
                startRetailerProvisioning()
            }
            .setNegativeButton("❌ DECLINE - EXIT") { _, _ ->
                finish()
            }
            .setCancelable(false)
            .show()
    }
    
    private fun startRetailerProvisioning() {
        AlertDialog.Builder(this)
            .setTitle("Retailer Provisioning Method")
            .setMessage("""
                How did you receive this device?
                
                1. QR CODE FROM RETAILER (Recommended)
                   • Retailer provided QR code
                   • Contains retailer & customer info
                   • Automatic setup
                
                2. MANUAL ENTRY
                   • Enter retailer and customer details
                   • For testing or manual setup
                
                3. RETAILER ASSISTED SETUP
                   • Retailer will help via USB/ADB
                   • For complex cases
            """.trimIndent())
            .setPositiveButton("Scan Retailer QR") { _, _ ->
                startRetailerQrScan()
            }
            .setNeutralButton("Manual Entry") { _, _ ->
                showRetailerManualEntry()
            }
            .setNegativeButton("Retailer Assistance") { _, _ ->
                showRetailerAssistance()
            }
            .show()
    }
    
    private fun startRetailerQrScan() {
        // Simple QR input dialog
        val editText = android.widget.EditText(this).apply {
            hint = "Paste QR data or scan with camera"
            setLines(3)
        }
        
        AlertDialog.Builder(this)
            .setTitle("Retailer QR Code")
            .setMessage("Enter QR code data provided by your retailer:")
            .setView(editText)
            .setPositiveButton("Process QR") { _, _ ->
                val qrData = editText.text.toString()
                if (qrData.isNotBlank()) {
                    processRetailerQrData(qrData)
                } else {
                    Toast.makeText(this, "Please enter QR data", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Use Camera") { _, _ ->
                openCameraForQr()
            }
            .show()
    }
    
    private fun processRetailerQrData(qrData: String) {
        try {
            // QR format for retailer provisioning
            // Example: {"retailer_id":"RET001","retailer_name":"ABC Mobile","retailer_phone":"017XXXXXXXX",
            //           "customer_id":"CUST123","device_imei":"123456789012345","total_amount":25000,"emi_months":12}
            
            // For now, parse simple format: RETAILER_ID:CUSTOMER_ID:DEVICE_IMEI
            val parts = qrData.split(":")
            
            if (parts.size >= 3) {
                val retailerId = parts[0]
                val customerId = parts[1]
                val deviceImei = parts[2]
                
                // Show confirmation
                showRetailerConfirmation(retailerId, customerId, deviceImei)
            } else {
                // Try JSON parsing
                parseJsonQrData(qrData)
            }
            
        } catch (e: Exception) {
            Toast.makeText(this, "Invalid QR format: ${e.message}", Toast.LENGTH_LONG).show()
            showRetailerManualEntry()
        }
    }
    
    private fun parseJsonQrData(jsonData: String) {
        // Simple JSON parsing (for now)
        // In production, use Gson/Jackson
        val retailerId = extractFromJson(jsonData, "retailer_id")
        val retailerName = extractFromJson(jsonData, "retailer_name")
        val retailerPhone = extractFromJson(jsonData, "retailer_phone")
        val customerId = extractFromJson(jsonData, "customer_id")
        val deviceImei = extractFromJson(jsonData, "device_imei")
        
        if (retailerId != null && customerId != null) {
            // Create CustomerData with retailer info
            val customerData = CustomerData(
                customerId = customerId,
                customerName = "Customer Name", // Will be updated
                customerPhone = "", // Will be updated
                deviceImei = deviceImei ?: "UNKNOWN",
                deviceModel = android.os.Build.MODEL,
                
                // Retailer Information (IMPORTANT)
                retailerId = retailerId,
                retailerName = retailerName ?: "Retailer",
                retailerPhone = retailerPhone ?: "",
                
                // Dealer information (optional, not for control)
                dealerId = "DEALER_REF", // Reference only
                dealerName = "Parent Dealer",
                
                // EMI Information
                totalAmount = 0.0, // Will be updated
                downPayment = 0.0,
                installmentAmount = 0.0,
                installmentCount = 0,
                firstInstallmentDate = Date(),
                nextInstallmentDate = Date(),
                
                // Token Information
                retailerTokenBalance = 10, // Default tokens
                requiredTokensPerLock = 1
            )
            
            // Save customer data
            SecureStorage.saveCustomerData(this, customerData)
            
            // Show final confirmation
            showDeviceOwnerActivationDialog(retailerName ?: "Retailer")
        }
    }
    
    private fun extractFromJson(json: String, key: String): String? {
        val pattern = "\"$key\"\\s*:\\s*\"([^\"]+)\"".toRegex()
        return pattern.find(json)?.groupValues?.get(1)
    }
    
    private fun showRetailerConfirmation(retailerId: String, customerId: String, deviceImei: String) {
        AlertDialog.Builder(this)
            .setTitle("Confirm Retailer Assignment")
            .setMessage("""
                ✅ RETAILER PROVISIONING CONFIRMATION
                
                Retailer ID: $retailerId
                Customer ID: $customerId
                Device IMEI: $deviceImei
                
                This device will be controlled by Retailer: $retailerId
                
                • Retailer can lock/unlock device
                • Retailer receives payment alerts
                • Retailer manages token usage
                • Contact retailer for any issues
                
                Proceed with Device Owner activation?
            """.trimIndent())
            .setPositiveButton("✅ ACTIVATE RETAILER CONTROL") { _, _ ->
                activateDeviceOwnerForRetailer(retailerId, customerId, deviceImei)
            }
            .setNegativeButton("Cancel", null)
            .setCancelable(false)
            .show()
    }
    
    private fun showRetailerManualEntry() {
        // Simple form for manual entry
        AlertDialog.Builder(this)
            .setTitle("Manual Retailer Setup")
            .setMessage("Enter retailer and customer details:")
            .setView(android.widget.ScrollView(this).apply {
                addView(android.widget.LinearLayout(this@DeviceOwnerProvisioningActivity).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    addView(android.widget.EditText(context).apply {
                        hint = "Retailer ID"
                        tag = "retailer_id"
                    })
                    addView(android.widget.EditText(context).apply {
                        hint = "Retailer Name"
                        tag = "retailer_name"
                    })
                    addView(android.widget.EditText(context).apply {
                        hint = "Retailer Phone"
                        tag = "retailer_phone"
                        inputType = android.text.InputType.TYPE_CLASS_PHONE
                    })
                    addView(android.widget.EditText(context).apply {
                        hint = "Customer ID"
                        tag = "customer_id"
                    })
                })
            })
            .setPositiveButton("Save & Activate") { dialog, _ ->
                val layout = (dialog as AlertDialog).findViewById<android.widget.LinearLayout>(android.R.id.custom)
                val fields = layout?.let { getEditTextValues(it) }
                fields?.let { processManualEntry(it) }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    
    private fun getEditTextValues(layout: android.widget.LinearLayout): Map<String, String> {
        val values = mutableMapOf<String, String>()
        for (i in 0 until layout.childCount) {
            val view = layout.getChildAt(i)
            if (view is android.widget.EditText) {
                val tag = view.tag as? String
                val value = view.text.toString()
                if (tag != null && value.isNotBlank()) {
                    values[tag] = value
                }
            }
        }
        return values
    }
    
    private fun processManualEntry(fields: Map<String, String>) {
        val retailerId = fields["retailer_id"] ?: "RETAILER_001"
        val customerId = fields["customer_id"] ?: "CUSTOMER_001"
        
        // Create basic customer data
        val customerData = CustomerData(
            customerId = customerId,
            customerName = "Customer",
            customerPhone = "",
            deviceImei = android.os.Build.getSerial() ?: "UNKNOWN",
            deviceModel = android.os.Build.MODEL,
            
            retailerId = retailerId,
            retailerName = fields["retailer_name"] ?: "Retailer",
            retailerPhone = fields["retailer_phone"] ?: "",
            
            dealerId = "DEALER_REF",
            dealerName = "Parent Dealer",
            
            totalAmount = 0.0,
            downPayment = 0.0,
            installmentAmount = 0.0,
            installmentCount = 0,
            firstInstallmentDate = Date(),
            nextInstallmentDate = Date(),
            
            retailerTokenBalance = 10,
            requiredTokensPerLock = 1
        )
        
        SecureStorage.saveCustomerData(this, customerData)
        activateDeviceOwnerForRetailer(retailerId, customerId, customerData.deviceImei)
    }
    
    private fun showRetailerAssistance() {
        AlertDialog.Builder(this)
            .setTitle("Retailer Assistance Required")
            .setMessage("""
                🔧 RETAILER SETUP INSTRUCTIONS
                
                Please provide this to your retailer:
                
                Retailer should run this ADB command:
                -------------------------------------
                adb shell dpm set-device-owner \
                    $packageName/.receiver.DeviceOwnerReceiver
                
                After activation:
                1. Device will reboot
                2. Retailer control activated
                3. Device will show retailer info
                4. Retailer can now lock/unlock
                
                Contact your retailer for assistance:
                📞 [RETAILER_PHONE]
            """.trimIndent())
            .setPositiveButton("Copy ADB Command") { _, _ ->
                copyToClipboard("adb shell dpm set-device-owner $packageName/.receiver.DeviceOwnerReceiver")
                Toast.makeText(this, "Command copied", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("OK", null)
            .show()
    }
    
    private fun openCameraForQr() {
        // Simple camera intent for QR
        try {
            val intent = Intent("com.google.zxing.client.android.SCAN")
            intent.putExtra("SCAN_MODE", "QR_CODE_MODE")
            startActivityForResult(intent, PROVISIONING_REQUEST_CODE)
        } catch (e: Exception) {
            Toast.makeText(this, "Install QR scanner app", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun activateDeviceOwnerForRetailer(retailerId: String, customerId: String, deviceImei: String) {
        // Start Device Owner activation
        val intent = Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_DEVICE).apply {
            putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                ComponentName(this@DeviceOwnerProvisioningActivity, DeviceOwnerReceiver::class.java)
            )
            // Add retailer info
            putExtra("retailer_id", retailerId)
            putExtra("customer_id", customerId)
            putExtra("device_imei", deviceImei)
        }
        
        try {
            startActivityForResult(intent, PROVISIONING_REQUEST_CODE)
        } catch (e: Exception) {
            Toast.makeText(this, "Device Owner setup failed", Toast.LENGTH_LONG).show()
            showRetailerAssistance()
        }
    }
    
    private fun showDeviceOwnerActivationDialog(retailerName: String) {
        AlertDialog.Builder(this)
            .setTitle("Activate Device Owner")
            .setMessage("""
                🚀 FINAL STEP: DEVICE OWNER ACTIVATION
                
                Device will now become Device Owner controlled by:
                📱 Retailer: $retailerName
                
                This enables:
                ✅ Permanent installation
                ✅ Retailer remote control
                ✅ Factory reset protection
                ✅ USB debugging blocked
                
                Click ACTIVATE to proceed.
            """.trimIndent())
            .setPositiveButton("✅ ACTIVATE NOW") { _, _ ->
                startDeviceOwnerActivation()
            }
            .setNegativeButton("Cancel", null)
            .setCancelable(false)
            .show()
    }
    
    private fun startDeviceOwnerActivation() {
        val intent = Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_DEVICE).apply {
            putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                ComponentName(this@DeviceOwnerProvisioningActivity, DeviceOwnerReceiver::class.java)
            )
        }
        
        startActivityForResult(intent, PROVISIONING_REQUEST_CODE)
    }
    
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        
        if (requestCode == PROVISIONING_REQUEST_CODE) {
            if (resultCode == Activity.RESULT_OK) {
                onRetailerProvisioningSuccess()
            } else {
                Toast.makeText(this, "Activation cancelled", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun onRetailerProvisioningSuccess() {
        Toast.makeText(this, "✅ RETAILER CONTROL ACTIVATED!", Toast.LENGTH_LONG).show()
        
        // Save status
        SecureStorage.setDeviceProvisioned(this, true)
        SecureStorage.setDeviceOwnerEnabled(this, true)
        SecureStorage.setRetailerControlEnabled(this, true)
        
        // Start lock screen (showing retailer info)
        startLockScreen()
    }
    
    private fun startLockScreen() {
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
        finish()
    }
    
    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(android.content.ClipboardManager::class.java)
        val clip = android.content.ClipData.newPlainText("ADB Command", text)
        clipboard.setPrimaryClip(clip)
    }
}