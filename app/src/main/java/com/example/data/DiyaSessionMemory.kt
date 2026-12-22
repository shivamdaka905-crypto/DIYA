package com.example.data

/**
 * Shared in-process short-term working memory so Chat, Voice, Screen-Off Service,
 * and the Autonomous Screen Agent NEVER forget who the user just talked about
 * ("Ravi ko call laga" -> "usko hi likh ke call laga" resolves "usko" -> "Ravi"),
 * which app was just used, or what was last seen on screen.
 */
object DiyaSessionMemory {
    @Volatile
    var lastMentionedContact: String = ""
        private set

    @Volatile
    var lastMentionedEmail: String = ""
        private set

    @Volatile
    var lastMentionedApp: String = ""
        private set

    @Volatile
    var lastMentionedMessage: String = ""
        private set

    @Volatile
    var lastScreenPackage: String = ""
        private set

    @Volatile
    var lastScreenSnippet: String = ""
        private set

    @Volatile
    var lastActionSummary: String = ""
        private set

    @Volatile
    var lastUpdatedAtMs: Long = 0L
        private set

    private val knownPronouns = setOf(
        "usko", "isko", "use", "unhe", "unhein", "unko", "usse", "isse",
        "him", "her", "them", "that", "same", "same person", "wahi", "wohi",
        "उसको", "इसको", "उसे", "उन्हें", "उनको", "उससे", "वही", "ओकरा", "उनका", "उसलाई",
    )

    fun isPronounTarget(raw: String): Boolean {
        val clean = raw.trim().lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), "").trim()
        if (clean.isEmpty()) return false
        return clean in knownPronouns
    }

    fun resolveContact(candidate: String, fallbackNotificationSender: String = ""): String {
        val clean = candidate.trim()
        if (clean.isNotBlank() && !isPronounTarget(clean)) {
            return clean
        }
        if (lastMentionedContact.isNotBlank()) return lastMentionedContact
        return fallbackNotificationSender.trim()
    }

    fun recordContact(contact: String) {
        val clean = contact.trim()
            .removePrefix("video ").trim()
        if (clean.isNotBlank() && !isPronounTarget(clean) && clean.length in 2..48) {
            lastMentionedContact = clean
            lastUpdatedAtMs = System.currentTimeMillis()
        }
    }

    fun recordEmail(email: String) {
        val clean = email.trim()
        if (clean.contains("@") && clean.length <= 120) {
            lastMentionedEmail = clean
            lastUpdatedAtMs = System.currentTimeMillis()
        }
    }

    fun recordApp(appName: String) {
        val clean = appName.trim()
        if (clean.isNotBlank() && clean.length <= 48) {
            lastMentionedApp = clean
            lastUpdatedAtMs = System.currentTimeMillis()
        }
    }

    fun recordMessage(text: String) {
        val clean = text.trim()
        if (clean.isNotBlank()) {
            lastMentionedMessage = clean.take(180)
            lastUpdatedAtMs = System.currentTimeMillis()
        }
    }

    fun recordScreenObservation(pkg: String, snippet: String) {
        val cleanSnippet = snippet.replace(Regex("\\s+"), " ").trim().take(360)
        if (cleanSnippet.isNotBlank()) {
            lastScreenPackage = pkg.trim()
            lastScreenSnippet = cleanSnippet
            lastUpdatedAtMs = System.currentTimeMillis()
        }
    }

    fun recordAction(summary: String) {
        val clean = summary.trim().take(200)
        if (clean.isNotBlank()) {
            lastActionSummary = clean
            lastUpdatedAtMs = System.currentTimeMillis()
        }
    }

    /**
     * Extracts contact/email/app mentions naturally from an executed action plan so follow-up turns
     * always remember the active context.
     */
    fun recordFromActionPlan(plan: DiyaActionPlan) {
        when (plan.actionType) {
            "DIAL_NUMBER", "WHATSAPP_CALL", "WHATSAPP_SEND_MESSAGE", "WHATSAPP_SEND_VOICE_NOTE", "SEND_SMS" -> {
                if (plan.actionTarget.isNotBlank()) recordContact(plan.actionTarget)
                if (plan.actionValue.isNotBlank()) recordMessage(plan.actionValue)
            }
            "SEND_EMAIL" -> {
                val target = plan.actionTarget.trim()
                if (target.contains("@")) recordEmail(target) else if (target.isNotBlank()) recordContact(target)
                if (plan.actionValue.isNotBlank()) recordMessage(plan.actionValue)
                recordApp("Gmail")
            }
            "OPEN_APP" -> {
                if (plan.actionTarget.isNotBlank()) recordApp(plan.actionTarget)
            }
            "APP_PROMPT_SEND" -> {
                if (plan.actionTarget.isNotBlank()) recordApp(plan.actionTarget)
                if (plan.actionValue.isNotBlank()) recordMessage(plan.actionValue)
            }
            "REPLY_NOTIFICATION" -> {
                if (plan.actionTarget.isNotBlank()) recordContact(plan.actionTarget)
                if (plan.actionValue.isNotBlank()) recordMessage(plan.actionValue)
            }
        }
    }

    fun buildContextSnippet(): String {
        val parts = mutableListOf<String>()
        if (lastMentionedContact.isNotBlank()) parts += "Last person/contact talked about: $lastMentionedContact"
        if (lastMentionedEmail.isNotBlank()) parts += "Last email: $lastMentionedEmail"
        if (lastMentionedApp.isNotBlank()) parts += "Last app used: $lastMentionedApp"
        if (lastMentionedMessage.isNotBlank()) parts += "Last message/prompt: \"$lastMentionedMessage\""
        if (lastActionSummary.isNotBlank()) parts += "Last action result: $lastActionSummary"
        if (lastScreenSnippet.isNotBlank()) {
            val label = if (lastScreenPackage.isNotBlank()) "($lastScreenPackage) " else ""
            parts += "Last seen on screen $label: $lastScreenSnippet"
        }
        return parts.joinToString(" | ")
    }

    fun clear() {
        lastMentionedContact = ""
        lastMentionedEmail = ""
        lastMentionedApp = ""
        lastMentionedMessage = ""
        lastScreenPackage = ""
        lastScreenSnippet = ""
        lastActionSummary = ""
        lastUpdatedAtMs = 0L
    }
}
