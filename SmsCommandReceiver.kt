package com.rohan.smartemilocker.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.telephony.SmsMessage
import android.widget.Toast
import com.rohan.smartemilocker.data.SecureStorage
import com.rohan.smartemilocker.data.models.CustomerData
import com.rohan.smartemilocker.lock.LockManager
import java.security.MessageDigest

/**
 * Receives SMS commands from retailer to lock/unlock device
 * Commands format: 
 * - LOCK [SECRET_CODE]
 * - UNLOCK [SECRET_CODE]
 * - STATUS
 * - PAYMENT [AMOUNT] [RECEIPT_NO]
 */
class SmsCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.provider.Telephony.SMS_RECEIVED") {
            return
        }

        // Check if device is provisioned
        if (!SecureStorage.isDeviceProvisioned(context)) {
            return
        }

        // Extract SMS
        val bundle = intent.extras ?: return
        val pdus = bundle.get("pdus") as? Array<*> ?: return
        val messages = arrayOfNulls<SmsMessage>(pdus.size)

        for (i in pdus.indices) {
            val pdu = pdus[i] as ByteArray
            messages[i] = SmsMessage.createFromPdu(pdu)
        }

        // Process each SMS
        for (sms in messages) {
            sms?.let { processSms(it, context) }
        }
    }

    private fun processSms(sms: SmsMessage, context: Context) {
        val sender = sms.originatingAddress ?: return
        val message = sms.messageBody ?: return

        // Get customer data
        val customerData = SecureStorage.getCustomerData(context) ?: return

        // Check if sender is retailer
        if (!isRetailerNumber(sender, customerData.retailerPhone)) {
            return
        }

        // Parse command
        val command = parseCommand(message)

        when (command.type) {
            CommandType.LOCK -> {
                if (validateSecretCode(command.secretCode, customerData)) {
                    lockDevice(context)
                    sendConfirmationSms(context, sender, "DEVICE_LOCKED")
                }
            }
            
            CommandType.UNLOCK -> {
                if (validateSecretCode(command.secretCode, customerData)) {
                    unlockDevice(context)
                    sendConfirmationSms(context, sender, "DEVICE_UNLOCKED")
                }
            }
            
            CommandType.STATUS -> {
                sendStatusSms(context, sender)
            }
            
            CommandType.PAYMENT -> {
                if (command.amount > 0 && command.receiptNo.isNotBlank()) {
                    recordPayment(context, command.amount, command.receiptNo, customerData)
                    sendConfirmationSms(context, sender, "PAYMENT_RECORDED:${command.receiptNo}")
                }
            }
            
            CommandType.UNKNOWN -> {
                // Unknown command
            }
        }
    }

    private fun isRetailerNumber(sender: String, retailerPhone: String): Boolean {
        // Normalize phone numbers
        val normalizedSender = sender.replace(Regex("[^0-9]"), "")
        val normalizedRetailer = retailerPhone.replace(Regex("[^0-9]"), "")
        
        return normalizedSender.endsWith(normalizedRetailer) || 
               normalizedRetailer.endsWith(normalizedSender)
    }

    private fun parseCommand(message: String): SmsCommand {
        val parts = message.trim().split(Regex("\\s+"))
        if (parts.isEmpty()) return SmsCommand(CommandType.UNKNOWN)

        return when (parts[0].uppercase()) {
            "LOCK" -> {
                if (parts.size >= 2) {
                    SmsCommand(CommandType.LOCK, secretCode = parts[1])
                } else {
                    SmsCommand(CommandType.UNKNOWN)
                }
            }
            
            "UNLOCK" -> {
                if (parts.size >= 2) {
                    SmsCommand(CommandType.UNLOCK, secretCode = parts[1])
                } else {
                    SmsCommand(CommandType.UNKNOWN)
                }
            }
            
            "STATUS" -> {
                SmsCommand(CommandType.STATUS)
            }
            
            "PAYMENT" -> {
                if (parts.size >= 3) {
                    val amount = parts[1].toFloatOrNull() ?: 0f
                    SmsCommand(CommandType.PAYMENT, amount = amount, receiptNo = parts[2])
                } else {
                    SmsCommand(CommandType.UNKNOWN)
                }
            }
            
            else -> SmsCommand(CommandType.UNKNOWN)
        }
    }

private fun validateSecretCode(code: String, customerData: CustomerData): Boolean {
    // Option 1: Use secretCodeHash if available
    if (customerData.secretCodeHash.isNotEmpty()) {
        val hashedInput = hashString(code + customerData.deviceImei)
        return hashedInput == customerData.secretCodeHash
    }
    
    // Option 2: Fallback to secretKey (existing implementation)
    val hashedInput = hashString(code + customerData.deviceImei)
    return hashedInput == hashString(customerData.secretKey + customerData.deviceImei)
}

    private fun hashString(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun lockDevice(context: Context) {
        LockManager.lockDevice(context)
        Toast.makeText(context, "Device locked remotely", Toast.LENGTH_LONG).show()
    }

    private fun unlockDevice(context: Context) {
        LockManager.unlockDevice(context)
        Toast.makeText(context, "Device unlocked remotely", Toast.LENGTH_LONG).show()
    }

    private fun sendConfirmationSms(context: Context, toNumber: String, message: String) {
        try {
            val smsManager = android.telephony.SmsManager.getDefault()
            smsManager.sendTextMessage(
                toNumber,
                null,
                message,
                null,
                null
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun sendStatusSms(context: Context, toNumber: String) {
        val customerData = SecureStorage.getCustomerData(context) ?: return
        
        val status = StringBuilder()
        status.append("STATUS_REPORT\n")
        status.append("Customer: ${customerData.customerName}\n")
        status.append("Device: ${customerData.deviceImei}\n")
        status.append("Remaining: ₹${customerData.remainingAmount}\n")
        status.append("Next Due: ${customerData.nextInstallmentDate}\n")
        status.append("Is Locked: ${LockManager.isDeviceLocked(context)}\n")
        status.append("Last Update: ${java.util.Date()}")
        
        sendConfirmationSms(context, toNumber, status.toString())
    }

    private fun recordPayment(context: Context, amount: Float, receiptNo: String, customerData: CustomerData) {
        // Update payment record in SecureStorage
        val updatedData = customerData.copy(
            remainingAmount = customerData.remainingAmount - amount
        )
        SecureStorage.saveCustomerData(context, updatedData)
        
        // Check if device should be unlocked
        if (updatedData.remainingAmount <= 0) {
            unlockDevice(context)
        }
    }

    data class SmsCommand(
        val type: CommandType,
        val secretCode: String = "",
        val amount: Float = 0f,
        val receiptNo: String = ""
    )

    enum class CommandType {
        LOCK, UNLOCK, STATUS, PAYMENT, UNKNOWN
    }
}