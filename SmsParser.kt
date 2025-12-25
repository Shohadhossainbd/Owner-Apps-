package com.rohan.smartemilocker.sms  // ✅ Keep this as .sms (utility class)

import java.util.regex.Pattern

object SmsParser {
    
    private const val LOCK_PATTERN = "^LOCK\\s+([A-Z0-9]{6,})$"
    private const val UNLOCK_PATTERN = "^UNLOCK\\s+([A-Z0-9]{6,})$"
    private const val STATUS_PATTERN = "^STATUS$"
    private const val PAYMENT_PATTERN = "^PAYMENT\\s+(\\d+(\\.\\d+)?)\\s+([A-Z0-9]+)$"
    
    fun parse(message: String): ParsedCommand {
        return when {
            matchesPattern(message, LOCK_PATTERN) -> parseLockCommand(message)
            matchesPattern(message, UNLOCK_PATTERN) -> parseUnlockCommand(message)
            matchesPattern(message, STATUS_PATTERN) -> ParsedCommand(CommandType.STATUS)
            matchesPattern(message, PAYMENT_PATTERN) -> parsePaymentCommand(message)
            else -> ParsedCommand(CommandType.UNKNOWN)
        }
    }
    
    private fun parseLockCommand(message: String): ParsedCommand {
        val pattern = Pattern.compile(LOCK_PATTERN)
        val matcher = pattern.matcher(message)
        
        return if (matcher.find()) {
            ParsedCommand(
                type = CommandType.LOCK,
                secretCode = matcher.group(1)
            )
        } else {
            ParsedCommand(CommandType.UNKNOWN)
        }
    }
    
    private fun parseUnlockCommand(message: String): ParsedCommand {
        val pattern = Pattern.compile(UNLOCK_PATTERN)
        val matcher = pattern.matcher(message)
        
        return if (matcher.find()) {
            ParsedCommand(
                type = CommandType.UNLOCK,
                secretCode = matcher.group(1)
            )
        } else {
            ParsedCommand(CommandType.UNKNOWN)
        }
    }
    
    private fun parsePaymentCommand(message: String): ParsedCommand {
        val pattern = Pattern.compile(PAYMENT_PATTERN)
        val matcher = pattern.matcher(message)
        
        return if (matcher.find()) {
            ParsedCommand(
                type = CommandType.PAYMENT,
                amount = matcher.group(1).toFloat(),
                receiptNo = matcher.group(3)
            )
        } else {
            ParsedCommand(CommandType.UNKNOWN)
        }
    }
    
    private fun matchesPattern(text: String, pattern: String): Boolean {
        return Pattern.matches(pattern, text.trim())
    }
    
    data class ParsedCommand(
        val type: CommandType,
        val secretCode: String = "",
        val amount: Float = 0f,
        val receiptNo: String = ""
    )
    
    enum class CommandType {
        LOCK, UNLOCK, STATUS, PAYMENT, UNKNOWN
    }
}
