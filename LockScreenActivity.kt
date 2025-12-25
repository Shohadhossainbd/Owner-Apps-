package com.rohan.smartemilocker.lock

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telephony.TelephonyManager
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.rohan.smartemilocker.R
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData
import com.rohan.smartemilocker.receiver.DeviceOwnerReceiver
import com.rohan.smartemilocker.utils.DateUtils
import java.text.NumberFormat
import java.util.*

class LockScreenActivity : AppCompatActivity() {

    private lateinit var tvCustomerName: TextView
    private lateinit var tvDueAmount: TextView
    private lateinit var tvDueDate: TextView
    private lateinit var tvOverdueDays: TextView
    private lateinit var tvDealerContact: TextView
    private lateinit var btnEmergencyCall: Button
    private lateinit var btnContactDealer: Button
    private lateinit var btnMakePayment: Button
    
    private lateinit var devicePolicyManager: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private lateinit var customerData: CustomerData
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Set fullscreen immersive mode
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        )
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            window.decorView.systemUiVisibility = (
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        }
        
        setContentView(R.layout.activity_lock_screen)
        
        // Initialize Device Policy Manager
        devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, DeviceOwnerReceiver::class.java)
        
        // Initialize views
        initViews()
        
        // Load customer data
        loadCustomerData()
        
        // Start kiosk mode
        startKioskMode()
        
        // Disable system UI
        disableSystemUI()
        
        // Check if device should be locked
        checkLockStatus()
    }
    
    private fun initViews() {
        tvCustomerName = findViewById(R.id.tvCustomerName)
        tvDueAmount = findViewById(R.id.tvDueAmount)
        tvDueDate = findViewById(R.id.tvDueDate)
        tvOverdueDays = findViewById(R.id.tvOverdueDays)
        tvDealerContact = findViewById(R.id.tvDealerContact)
        btnEmergencyCall = findViewById(R.id.btnEmergencyCall)
        btnContactDealer = findViewById(R.id.btnContactDealer)
        btnMakePayment = findViewById(R.id.btnMakePayment)
        
        // Set button listeners
        btnEmergencyCall.setOnClickListener { makeEmergencyCall() }
        btnContactDealer.setOnClickListener { contactDealer() }
        btnMakePayment.setOnClickListener { showPaymentOptions() }
    }
    
    private fun loadCustomerData() {
        customerData = SecureStorage.getCustomerData(this)
            ?: throw IllegalStateException("Customer data not found")
        
        // Format currency
        val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        val dueAmount = customerData.getTotalDue()
        val dueAmountStr = currencyFormat.format(dueAmount.toDouble())
        
        // Calculate overdue days
        val now = Calendar.getInstance().time
        val overdueDays = DateUtils.getDaysBetween(customerData.nextInstallmentDate, now)
        
        // Update UI
        tvCustomerName.text = "Customer: ${customerData.customerName}"
        tvDueAmount.text = "Due Amount: $dueAmountStr"
        tvDueDate.text = "Due Date: ${DateUtils.formatDate(customerData.nextInstallmentDate)}"
        tvOverdueDays.text = "Overdue: $overdueDays days"
        tvDealerContact.text = "Dealer: ${customerData.dealerName} (${customerData.dealerPhone})"
        
        // Change color based on overdue days
        when {
            overdueDays > 7 -> {
                tvOverdueDays.setTextColor(resources.getColor(android.R.color.holo_red_dark))
            }
            overdueDays > 3 -> {
                tvOverdueDays.setTextColor(resources.getColor(android.R.color.holo_orange_dark))
            }
            else -> {
                tvOverdueDays.setTextColor(resources.getColor(android.R.color.holo_green_dark))
            }
        }
    }
    
    private fun startKioskMode() {
        if (devicePolicyManager.isDeviceOwnerApp(packageName)) {
            try {
                // Enable lock task mode
                val packages = arrayOf(packageName)
                devicePolicyManager.setLockTaskPackages(adminComponent, packages)
                
                // Start lock task
                startLockTask()
                
                // Disable keyguard
                devicePolicyManager.setKeyguardDisabled(adminComponent, true)
                
                // Disable status bar (Android P+)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    devicePolicyManager.setStatusBarDisabled(adminComponent, true)
                }
                
                // Disable camera
                devicePolicyManager.setCameraDisabled(adminComponent, true)
                
                // Set password minimum length
                devicePolicyManager.setPasswordMinimumLength(adminComponent, 6)
                
            } catch (e: SecurityException) {
                e.printStackTrace()
            }
        }
    }
    
    private fun disableSystemUI() {
        // Disable navigation buttons
        window.addFlags(WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            val decorView = window.decorView
            decorView.systemUiVisibility = (
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        }
    }
    
    private fun checkLockStatus() {
        // Check if device should be locked based on payment status
        val shouldLock = customerData.shouldLockDevice()
        
        if (shouldLock && !devicePolicyManager.isDeviceLocked) {
            devicePolicyManager.lockNow()
        }
    }
    
    private fun makeEmergencyCall() {
        try {
            // Allow emergency calls only
            val intent = Intent(Intent.ACTION_CALL)
            intent.data = Uri.parse("tel:112") // Emergency number
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)
            Toast.makeText(this, "Emergency calls only", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot make emergency call", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun contactDealer() {
        try {
            // Call dealer
            val intent = Intent(Intent.ACTION_CALL)
            intent.data = Uri.parse("tel:${customerData.dealerPhone}")
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)
        } catch (e: Exception) {
            // Try to send SMS if call fails
            sendSmsToDealer()
        }
    }
    
    private fun sendSmsToDealer() {
        try {
            val smsManager = android.telephony.SmsManager.getDefault()
            val message = "EMI Payment Inquiry - ${customerData.customerName} - Device: ${customerData.deviceImei}"
            smsManager.sendTextMessage(
                customerData.dealerPhone,
                null,
                message,
                null,
                null
            )
            Toast.makeText(this, "SMS sent to dealer", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot contact dealer", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun showPaymentOptions() {
        // Show payment options dialog
        val paymentOptions = arrayOf(
            "Cash Payment to Dealer",
            "Bank Transfer",
            "Mobile Banking",
            "Cancel"
        )
        
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Payment Options")
            .setItems(paymentOptions) { dialog, which ->
                when (which) {
                    0 -> showCashPaymentInstructions()
                    1 -> showBankDetails()
                    2 -> showMobileBankingDetails()
                    // Cancel - do nothing
                }
            }
            .show()
    }
    
    private fun showCashPaymentInstructions() {
        val message = """
            Cash Payment Instructions:
            
            1. Visit ${customerData.dealerName}
            2. Address: ${customerData.dealerAddress ?: "Contact dealer for address"}
            3. Pay ₹${customerData.getTotalDue()} 
            4. Get receipt from dealer
            5. Device will unlock within 1 hour after payment
            
            Contact: ${customerData.dealerPhone}
        """.trimIndent()
        
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Cash Payment")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }
    
    private fun showBankDetails() {
        // Bank details would come from server/QR data
        val message = """
            Bank Transfer Details:
            
            Bank: Rohan EMI Bank
            Account: 1234567890
            IFSC: ROHA0000123
            Amount: ₹${customerData.getTotalDue()}
            Reference: ${customerData.customerId}
            
            After payment, SMS 'PAID ${customerData.customerId}' to ${customerData.dealerPhone}
        """.trimIndent()
        
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Bank Transfer")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }
    
    private fun showMobileBankingDetails() {
        val message = """
            Mobile Banking:
            
            1. Send money to: ${customerData.dealerPhone}
            2. Amount: ₹${customerData.getTotalDue()}
            3. Reference: EMI-${customerData.customerId}
            4. Take screenshot of payment
            5. WhatsApp screenshot to ${customerData.dealerPhone}
        """.trimIndent()
        
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Mobile Banking")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }
    
    // Disable all hardware buttons
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_MENU -> true
            else -> super.onKeyDown(keyCode, event)
        }
    }
    
    override fun onBackPressed() {
        // Do nothing - prevent back button
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            disableSystemUI()
        }
    }
}
