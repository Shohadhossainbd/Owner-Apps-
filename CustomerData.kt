package com.rohan.smartemilocker.data.models

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.*

@Parcelize
data class CustomerData(
    // Customer Information
    val customerId: String,
    val customerName: String,
    val customerPhone: String,
    val customerAddress: String? = null,
    
    // Device Information
    val deviceImei: String,
    val deviceModel: String? = null,
    val devicePrice: Float,
    
    // ========== RETAILER INFORMATION (PRIMARY CONTROLLER) ==========
    val retailerId: String,           // Retailer ID (who controls this device)
    val retailerName: String,         // Retailer Name
    val retailerPhone: String,        // Retailer Contact Phone
    val retailerAddress: String? = null, // Retailer Address
    
    // ========== DEALER INFORMATION (REFERENCE ONLY) ==========
    val dealerId: String,            // Parent Dealer ID
    val dealerName: String,          // Dealer Name
    val dealerPhone: String? = null, // Dealer Phone (optional)
    
    // Payment Information
    val downPayment: Float,
    val totalAmount: Float,
    val remainingAmount: Float,
    val installmentType: InstallmentType, // MONTHLY, WEEKLY, DAILY
    val installmentAmount: Float,
    val installmentCount: Int,
    val currentInstallment: Int = 1,
    
    // ========== TOKEN INFORMATION (RETAILER CONTROL) ==========
    val retailerTokenBalance: Int = 10,    // Tokens available to retailer
    val requiredTokensPerLock: Int = 1,    // Tokens needed per lock/unlock
    val tokensUsed: Int = 0,               // Tokens already used
    
    // Dates
    val purchaseDate: Date,
    val firstInstallmentDate: Date,
    val nextInstallmentDate: Date,
    
    // Status
    val isActive: Boolean = true,
    val isLocked: Boolean = false,
    val lastPaymentDate: Date? = null,
    
    // Security
    val activationCode: String,
    val secretKey: String,
    val secretCodeHash: String = "",
    
    // ========== RETAILER SPECIFIC FIELDS ==========
    val retailerAssignedDate: Date = Date(), // When retailer got control
    val lastRetailerAction: String? = null,  // Last action by retailer
    val lastRetailerActionTime: Date? = null // When last action performed
    
) : Parcelable {
    
    fun getTotalDue(): Float {
        val missedInstallments = calculateMissedInstallments()
        return missedInstallments * installmentAmount
    }
    
    fun calculateMissedInstallments(): Int {
        val now = Calendar.getInstance().time
        if (now.before(nextInstallmentDate)) return 0
        
        val diff = now.time - nextInstallmentDate.time
        val daysMissed = diff / (1000 * 60 * 60 * 24)
        
        return when (installmentType) {
            InstallmentType.DAILY -> daysMissed.toInt()
            InstallmentType.WEEKLY -> (daysMissed / 7).toInt()
            InstallmentType.MONTHLY -> (daysMissed / 30).toInt()
        }.coerceAtLeast(0)
    }
    
    fun shouldLockDevice(): Boolean {
        return calculateMissedInstallments() > 0
    }
    
    // ========== RETAILER TOKEN METHODS ==========
    
    fun canRetailerLockDevice(): Boolean {
        // Retailer needs tokens to lock device
        return retailerTokenBalance >= requiredTokensPerLock
    }
    
    fun deductTokenForLock(): CustomerData {
        if (retailerTokenBalance >= requiredTokensPerLock) {
            return this.copy(
                retailerTokenBalance = retailerTokenBalance - requiredTokensPerLock,
                tokensUsed = tokensUsed + 1,
                lastRetailerAction = "DEVICE_LOCK",
                lastRetailerActionTime = Date()
            )
        }
        return this
    }
    
    fun deductTokenForUnlock(): CustomerData {
        if (retailerTokenBalance >= requiredTokensPerLock) {
            return this.copy(
                retailerTokenBalance = retailerTokenBalance - requiredTokensPerLock,
                tokensUsed = tokensUsed + 1,
                lastRetailerAction = "DEVICE_UNLOCK",
                lastRetailerActionTime = Date()
            )
        }
        return this
    }
    
    fun addTokensToRetailer(additionalTokens: Int): CustomerData {
        return this.copy(
            retailerTokenBalance = retailerTokenBalance + additionalTokens
        )
    }
    
    // ========== PAYMENT METHODS ==========
    
    fun recordPayment(amount: Float, newDueDate: Date): CustomerData {
        val newRemaining = remainingAmount - amount
        val newInstallment = if (newRemaining <= 0) {
            installmentCount // All paid
        } else {
            currentInstallment + 1
        }
        
        return this.copy(
            remainingAmount = newRemaining,
            currentInstallment = newInstallment,
            nextInstallmentDate = newDueDate,
            lastPaymentDate = Date(),
            isLocked = false // Unlock after payment
        )
    }
    
    // ========== DEVICE STATUS METHODS ==========
    
    fun lockDevice(): CustomerData {
        return this.copy(
            isLocked = true,
            lastRetailerAction = "MANUAL_LOCK",
            lastRetailerActionTime = Date()
        )
    }
    
    fun unlockDevice(): CustomerData {
        return this.copy(
            isLocked = false,
            lastRetailerAction = "MANUAL_UNLOCK",
            lastRetailerActionTime = Date()
        )
    }
    
    fun getRetailerInfo(): String {
        return """
            Retailer: $retailerName
            Phone: $retailerPhone
            ID: $retailerId
            Tokens: $retailerTokenBalance available
        """.trimIndent()
    }
    
    fun getPaymentSummary(): String {
        return """
            Total: ₹$totalAmount
            Paid: ₹${totalAmount - remainingAmount}
            Due: ₹$remainingAmount
            Next Due: ${nextInstallmentDate}
            Installment: $currentInstallment/$installmentCount
        """.trimIndent()
    }
}

@Parcelize
enum class InstallmentType : Parcelable {
    DAILY, WEEKLY, MONTHLY
}

// ========== TOKEN TRANSACTION MODEL ==========
@Parcelize
data class TokenTransaction(
    val transactionId: String,
    val retailerId: String,
    val dealerId: String?,
    val amount: Int,
    val transactionType: String, // ADD, DEDUCT, TRANSFER
    val timestamp: Date,
    val deviceId: String?,
    val customerId: String,
    val description: String
) : Parcelable

// ========== RETAILER ACTION LOG ==========
@Parcelize
data class RetailerActionLog(
    val actionId: String,
    val retailerId: String,
    val deviceId: String,
    val customerId: String,
    val actionType: String, // LOCK, UNLOCK, PAYMENT, TOKEN_ADD
    val actionTime: Date,
    val details: String,
    val tokenUsed: Boolean = false
) : Parcelable



