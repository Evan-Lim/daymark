package com.example.data

/**
 * Lightweight anti-spam and anti-doxxing validator for public Teams text
 * (display names, bios, custom team names, and descriptions).
 */
object ContentModerationValidator {
    const val MIN_DISPLAY_NAME = 2
    const val MAX_DISPLAY_NAME = 28
    const val MAX_BIO = 120
    const val MIN_TEAM_NAME = 2
    const val MAX_TEAM_NAME = 32
    const val MAX_TEAM_DESC = 80
    const val MAX_TEAMS_PER_USER = 5
    const val MAX_TEAM_MEMBERS = 50

    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val URL_REGEX = Regex("""(?i)(https?://|www\.|\b[a-z0-9\-]+\.(com|net|org|io|me|gg|co|edu|gov|my)\b|t\.me/|wa\.me/|discord\.gg/)""")
    private val PHONE_REGEX = Regex("""(\+?\d[\d\s\-().]{6,}\d)""")
    private val ADDRESS_REGEX = Regex("""(?i)\b\d{1,5}\s+[a-z]{2,}\s+(st|street|rd|road|ave|avenue|blvd|ln|lane|dr|drive|jalan|jln|lorong|taman)\b""")
    private val REPEATED_SPAM_REGEX = Regex("""(.)\1{5,}""")
    private val INVITE_CODE_REGEX = Regex("""^[A-Z0-9]{6}$""")

    sealed interface ValidationResult {
        data class Valid(val cleaned: String) : ValidationResult
        data class Invalid(val reason: String) : ValidationResult
    }

    fun validateDisplayName(raw: String): ValidationResult {
        val cleaned = raw.replace(Regex("""[\r\n\t]+"""), " ").trim()
        if (cleaned.length < MIN_DISPLAY_NAME) {
            return ValidationResult.Invalid("Display name must be at least $MIN_DISPLAY_NAME characters.")
        }
        if (cleaned.length > MAX_DISPLAY_NAME) {
            return ValidationResult.Invalid("Display name must be $MAX_DISPLAY_NAME characters or less.")
        }
        checkSafety(cleaned)?.let { return ValidationResult.Invalid(it) }
        return ValidationResult.Valid(cleaned)
    }

    fun validateBio(raw: String): ValidationResult {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.size > 2) {
            return ValidationResult.Invalid("Bio can have at most 2 lines.")
        }
        val cleaned = lines.joinToString("\n")
        if (cleaned.length > MAX_BIO) {
            return ValidationResult.Invalid("Bio must be $MAX_BIO characters or less.")
        }
        if (cleaned.isNotEmpty()) {
            checkSafety(cleaned)?.let { return ValidationResult.Invalid(it) }
        }
        return ValidationResult.Valid(cleaned)
    }

    fun validateTeamName(raw: String): ValidationResult {
        val cleaned = raw.replace(Regex("""[\r\n\t]+"""), " ").trim()
        if (cleaned.length < MIN_TEAM_NAME) {
            return ValidationResult.Invalid("Team name must be at least $MIN_TEAM_NAME characters.")
        }
        if (cleaned.length > MAX_TEAM_NAME) {
            return ValidationResult.Invalid("Team name must be $MAX_TEAM_NAME characters or less.")
        }
        checkSafety(cleaned)?.let { return ValidationResult.Invalid(it) }
        return ValidationResult.Valid(cleaned)
    }

    fun validateTeamDescription(raw: String): ValidationResult {
        val cleaned = raw.replace(Regex("""[\r\n\t]+"""), " ").trim()
        if (cleaned.length > MAX_TEAM_DESC) {
            return ValidationResult.Invalid("Description must be $MAX_TEAM_DESC characters or less.")
        }
        if (cleaned.isNotEmpty()) {
            checkSafety(cleaned)?.let { return ValidationResult.Invalid(it) }
        }
        return ValidationResult.Valid(cleaned)
    }

    fun extractInviteCode(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val candidate = when {
            trimmed.contains("/join/", ignoreCase = true) ->
                trimmed.substringAfterLast("/join/").substringBefore('?').substringBefore('#').trim()
            trimmed.startsWith("ticksh://", ignoreCase = true) ->
                trimmed.substringAfterLast('/').substringBefore('?').trim()
            else -> trimmed
        }.uppercase().filter { it.isLetterOrDigit() }
        return if (INVITE_CODE_REGEX.matches(candidate)) candidate else null
    }

    /**
     * Produces a safe default display name from a Google account name/email
     * so initial profile creation never violates anti-doxxing rules.
     */
    fun sanitizeInitialDisplayName(rawName: String?, fallbackPrefix: String = "Member"): String {
        val base = (rawName ?: "")
            .substringBefore('@')
            .replace(Regex("""[^A-Za-z0-9 ._\-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(MAX_DISPLAY_NAME)
        val result = validateDisplayName(base)
        return when (result) {
            is ValidationResult.Valid -> result.cleaned
            is ValidationResult.Invalid -> fallbackPrefix
        }
    }

    private fun checkSafety(text: String): String? {
        if (text.any { it.code < 32 && it != '\n' }) {
            return "Contains unsupported control characters."
        }
        if (EMAIL_REGEX.containsMatchIn(text)) {
            return "Email addresses are not allowed in public profiles or teams."
        }
        if (PHONE_REGEX.containsMatchIn(text)) {
            return "Phone numbers are not allowed to protect privacy."
        }
        if (URL_REGEX.containsMatchIn(text)) {
            return "External links and URLs are not allowed."
        }
        if (ADDRESS_REGEX.containsMatchIn(text)) {
            return "Physical street addresses are not allowed."
        }
        if (REPEATED_SPAM_REGEX.containsMatchIn(text)) {
            return "Avoid repeating the same character excessively."
        }
        return null
    }
}
