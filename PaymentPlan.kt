package com.rohan.smartemilocker.data.models

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.*

@Parcelize
data class PaymentPlan(
    val planId: String,
    val customerId: String,
    val deviceId: String,
    
    // Payment Schedule
    val schedule: List<PaymentSchedule>,
    
    // Current Status
    val paidInstallments: Int = 0,
    val totalPaid: Float = 0f,
    val nextDueDate: Date,
    
    // Overdue
    val isOverdue: Boolean = false,
    val overdueDays: Int = 0,
    val overdueAmount: Float = 0f,
    
    // Penalty
    val lateFeePerDay: Float = 0f,
    val totalPenalty: Float = 0f
) : Parcelable

@Parcelize
data class PaymentSchedule(
    val installmentNumber: Int,
    val dueDate: Date,
    val amount: Float,
    val isPaid: Boolean = false,
    val paymentDate: Date? = null,
    val penalty: Float = 0f
) : Parcelable
