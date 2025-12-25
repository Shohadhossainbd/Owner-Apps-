package com.rohan.smartemilocker.utils

import java.text.SimpleDateFormat
import java.util.*

object DateUtils {
    
    private const val DATE_FORMAT = "dd MMM yyyy"
    private const val DATETIME_FORMAT = "dd MMM yyyy HH:mm"
    private const val TIME_FORMAT = "HH:mm"
    
    fun formatDate(date: Date): String {
        return SimpleDateFormat(DATE_FORMAT, Locale.getDefault()).format(date)
    }
    
    fun formatDateTime(date: Date): String {
        return SimpleDateFormat(DATETIME_FORMAT, Locale.getDefault()).format(date)
    }
    
    fun formatTime(date: Date): String {
        return SimpleDateFormat(TIME_FORMAT, Locale.getDefault()).format(date)
    }
    
    fun parseDate(dateString: String): Date? {
        return try {
            SimpleDateFormat(DATE_FORMAT, Locale.getDefault()).parse(dateString)
        } catch (e: Exception) {
            null
        }
    }
    
    fun getDaysBetween(date1: Date, date2: Date): Int {
        val diff = date2.time - date1.time
        return (diff / (1000 * 60 * 60 * 24)).toInt()
    }
    
    fun addDays(date: Date, days: Int): Date {
        val calendar = Calendar.getInstance()
        calendar.time = date
        calendar.add(Calendar.DAY_OF_MONTH, days)
        return calendar.time
    }
    
    fun addMonths(date: Date, months: Int): Date {
        val calendar = Calendar.getInstance()
        calendar.time = date
        calendar.add(Calendar.MONTH, months)
        return calendar.time
    }
    
    fun isPastDue(dueDate: Date): Boolean {
        return Date().after(dueDate)
    }
    
    fun getNextDueDate(lastPayment: Date, frequency: String): Date {
        val calendar = Calendar.getInstance()
        calendar.time = lastPayment
        
        when (frequency.uppercase()) {
            "DAILY" -> calendar.add(Calendar.DAY_OF_MONTH, 1)
            "WEEKLY" -> calendar.add(Calendar.WEEK_OF_YEAR, 1)
            "MONTHLY" -> calendar.add(Calendar.MONTH, 1)
        }
        
        return calendar.time
    }
    
    fun getRemainingDays(dueDate: Date): Int {
        val now = Calendar.getInstance().time
        val diff = dueDate.time - now.time
        return (diff / (1000 * 60 * 60 * 24)).toInt().coerceAtLeast(0)
    }
}
