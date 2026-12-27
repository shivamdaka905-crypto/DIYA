package com.example.voice

/**
 * Fast local matcher for Wake Word ("Hey Diya" / "Wake up Diya" / "हे दिया"),
 * Sleep / Dismiss ("Hey Diya tum abhi jao" / "band ho jao" / "so jao"),
 * and incoming-notification voice reply intents across Hindi, Hinglish, Maithili, Nepali, and English.
 */
object DiyaWakeSleepHelper {

    private fun normalize(raw: String): String =
        raw.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun nameVariants(assistantName: String): List<String> {
        val clean = assistantName.trim().lowercase().ifBlank { "diya" }
        return listOf(clean, "diya", "dia", "deeya", "dhiya", "दिया", "दीया", "दिआ", "डिया").distinct()
    }

    fun isWakePhrase(raw: String, assistantName: String = "Diya"): Boolean {
        val norm = normalize(raw)
        if (norm.isBlank()) return false
        val names = nameVariants(assistantName)
        val hasName = names.any { it in norm }
        val directPhrases = listOf(
            "wake up", "uth jao", "utho", "jaag jao", "jaago", "jag jao",
            "chalu ho jao", "start ho jao", "on ho jao", "online ho jao", "sun rahi ho",
            "वेक अप", "जाग जाओ", "जागो", "उठ जाओ", "उठो", "जग जाओ",
            "चालू हो जाओ", "स्टार्ट हो जाओ", "ऑन हो जाओ", "सुन रही हो",
        )
        val greetings = listOf(
            "hey", "hi", "hii", "hello", "hlo", "ok", "okay", "suno", "sun", "oye", "are", "arrey",
            "हे", "हाय", "हेलो", "ओके", "सुनो", "सुन", "अरे", "ऐ",
        )
        if (hasName && directPhrases.any { it in norm }) return true
        if (hasName && greetings.any { g -> norm.startsWith("$g ") || " $g " in " $norm " }) return true
        if (names.any { norm == it }) return true
        if (norm in setOf("hey diya", "hi diya", "hello diya", "wake up diya", "हे दिया", "वेक अप दिया", "हेलो दिया", "वेक अप", "wake up")) {
            return true
        }
        return false
    }

    /**
     * Strips leading wake phrase ("Hey Diya, time kya hua" -> "time kya hua").
     * Returns empty string when the user ONLY called the wake word with no trailing command.
     */
    fun stripWakePrefix(raw: String, assistantName: String = "Diya"): String {
        val trimmed = raw.trim()
        val names = nameVariants(assistantName).joinToString("|") { Regex.escape(it) }
        val pattern = Regex(
            pattern = "^\\s*(?:hey|hi|hii|hello|hlo|ok|okay|wake\\s+up|uth\\s+jao|jaag\\s+jao|jag\\s+jao|suno|sun|oye|are|arrey|हे|हाय|हेलो|ओके|वेक\\s+अप|जाग\\s+जाओ|उठ\\s+जाओ|जग\\s+जाओ|सुनो|सुन|अरे)?\\s*(?:$names)\\s*[,।.!?:-]*\\s*(?:wake\\s+up|jaag\\s+jao|uth\\s+jao|chalu\\s+ho\\s+jao|on\\s+ho\\s+jao|वेक\\s+अप|जाग\\s+जाओ|उठ\\s+जाओ|चालू\\s+हो\\s+जाओ)?\\s*[,।.!?:-]*\\s*",
            option = RegexOption.IGNORE_CASE,
        )
        val stripped = pattern.replaceFirst(trimmed, "").trim()
        val normCheck = normalize(stripped)
        if (normCheck in setOf("chalu ho jao", "on ho jao", "wake up", "jaag jao", "uth jao", "चालू हो जाओ", "जाग जाओ", "उठ जाओ")) {
            return ""
        }
        return stripped
    }

    fun isSleepPhrase(raw: String, assistantName: String = "Diya"): Boolean {
        val norm = normalize(raw)
        if (norm.isBlank()) return false

        // Guard hardware/media commands like "flashlight band karo", "gaana band karo", "alarm band"
        val deviceKeywords = listOf(
            "torch", "flashlight", "light", "wifi", "wi fi", "bluetooth", "hotspot",
            "music", "song", "gaana", "gana", "video", "youtube", "alarm", "timer",
            "stopwatch", "volume", "sound", "mic", "camera", "screen", "recording",
            "call", "data", "internet", "location", "gps", "notification", "app",
            "टॉर्च", "फ्लैशलाइट", "लाइट", "गाना", "म्यूजिक", "वीडियो", "अलार्म",
            "टाइमर", "वॉल्यूम", "कैमरा", "स्क्रीन", "रिकॉर्डिंग", "कॉल", "वाईफाई", "ब्लूटूथ",
        )
        if (deviceKeywords.any { it in norm }) return false

        val names = nameVariants(assistantName)
        val hasName = names.any { it in norm }

        val strongSleepPhrases = listOf(
            "tum abhi jao", "abhi jao", "ab jao", "tum jao", "jao ab", "jao tum", "chali jao", "chale jao",
            "so jao", "soo jao", "go to sleep", "sleep mode", "go away", "stop listening",
            "band ho jao", "band ho ja", "off ho jao", "shut down", "shutdown", "power off",
            "chup ho jao", "chup raho", "aaram karo", "aram karo", "rest karo", "bye bye", "good night",
            "tum band ho jao", "apne aap band ho jao", "sunna band karo", "khud band ho jao",
            "तुम अभी जाओ", "अभी जाओ", "अब जाओ", "तुम जाओ", "जाओ अभी", "जाओ अब", "चली जाओ", "चले जाओ",
            "सो जाओ", "बंद हो जाओ", "बंद हो जा", "ऑफ हो जाओ", "शट डाउन", "चुप हो जाओ", "चुप रहो",
            "आराम करो", "सुनना बंद करो", "तुम बंद हो जाओ", "बाय बाय", "गुड नाइट", "आप जाओ",
            "जा सकती हो", "जा सकते हो", "अब बंद हो जाओ", "अभी बंद हो जाओ", "तुम जा सकती हो",
            "हट जाओ", "अहिले जाऊ", "तिमी जाऊ", "सुत", "बन्द होऊ", "आइजा", "जाह", "सूति जाऊ",
        )
        if (strongSleepPhrases.any { it in norm }) return true
        if (hasName && norm in setOf(
                "bye diya", "bye dia", "diya bye", "बाय दिया", "जाओ दिया", "दिया जाओ",
                "diya jao", "diya band", "बंद दिया", "diya stop", "stop diya", "diya sleep",
            )
        ) {
            return true
        }
        return false
    }

    fun isSkipReplyPhrase(raw: String): Boolean {
        val norm = normalize(raw)
        return norm in setOf(
            "no", "nope", "skip", "cancel", "rehne do", "rahne do", "chhodo", "chodo",
            "mat bhejo", "nahi", "nahi bhejna", "kuch nahi", "ignore", "nah", "dont reply", "don't reply",
            "नहीं", "मत भेजो", "रहने दो", "छोड़ दो", "छोड़ो", "कैंसल", "स्किप", "नको", "पर्दैन", "नै",
        )
    }

    fun isOtpMessage(text: String): Boolean {
        val lower = text.lowercase()
        val hasCode = Regex("\\b\\d{4,8}\\b").containsMatchIn(lower)
        val hasHint = listOf("otp", "one time password", "verification code", "security code", "passcode", "pin", "ओटीपी", "कोड")
            .any { it in lower }
        return hasCode && hasHint
    }

    /**
     * Checks if the utterance explicitly asks to send a reply to the latest notification/message,
     * returning (true, replyBody) when matched.
     */
    fun extractExplicitReplyBody(raw: String): Pair<Boolean, String> {
        val trimmed = raw.trim()
        val patterns = listOf(
            Regex("^(?:reply|रिप्लाई|जवाब)\\s*(?:bhejo|do|karo|send|भेजो|दो|करो)?\\s*(?:ki|that|कि|:|-)?\\s*(.+)$", RegexOption.IGNORE_CASE),
            Regex("^(?:isko|usko|unhe|unhein|usay|use|इसको|उसको|उन्हें)\\s*(?:reply|jawab|रिप्लाई|जवाब|bolo|bol do|बोलो|बोल दो)\\s*(?:ki|that|कि|bhejo|do|karo|भेजो|दो|करो|:|-)?\\s*(.+)$", RegexOption.IGNORE_CASE),
            Regex("^(?:message\\s*ka\\s*reply|मैसेज\\s*का\\s*रिप्लाई)\\s*(?:bhejo|do|karo|भेजो|दो|करो)?\\s*(?:ki|कि|:|-)?\\s*(.+)$", RegexOption.IGNORE_CASE),
        )
        for (p in patterns) {
            val m = p.find(trimmed)
            if (m != null) {
                val body = m.groupValues.getOrNull(1)?.trim().orEmpty()
                if (body.length >= 1) return true to body
            }
        }
        return false to ""
    }

    data class CallCommandParse(
        val isWhatsApp: Boolean,
        val isVideo: Boolean,
        val target: String,
        val isPronounTarget: Boolean = false,
    )

    fun isMessageOrSmsCommand(raw: String): Boolean {
        val norm = normalize(raw)
        if (norm.isBlank()) return false
        val msgWords = listOf(
            "message", "msg", "sms", "text ", "voice note", "voicenote", "chat ", "email", "mail ",
            "bhej", "bhejo", "likh", "likho", "reply", "pathau", "patha",
            "मैसेज", "मेसेज", "म्यासेज", "संदेश", "भेज", "भेजो", "लिख", "लिखो", "रिप्लाई", "जवाब",
            "पठा", "पठाउ", "पठाउनुहोस्", "पठाउनुस्", "दिअ",
        )
        return msgWords.any { it in norm }
    }

    /**
     * Parses active/incoming call controls:
     * answer/pick up, end/cut/reject/hang up, speaker on/off, mute/unmute, auto-answer on/off.
     */
    fun parseActiveCallAction(raw: String, assistantName: String = "Diya"): String? {
        val withoutWake = stripWakePrefix(raw, assistantName).ifBlank { raw }
        val norm = normalize(withoutWake)
        if (norm.isBlank()) return null

        val autoAnswerOff = listOf(
            "auto answer off", "auto answer band", "auto answer disable", "khud se call mat uthao",
            "khud call mat uthao", "auto pick off", "auto pickup off", "ऑटो आंसर बंद", "खुद कॉल मत उठाओ",
        )
        if (autoAnswerOff.any { it in norm }) return "DISABLE_AUTO_ANSWER"

        val autoAnswerOn = listOf(
            "auto answer on", "auto answer chalu", "auto answer enable", "auto answer start",
            "khud se call uthao", "khud call uthao", "khud se utha lo", "auto pick on", "auto pickup on",
            "ऑटो आंसर चालू", "ऑटो आंसर ऑन", "खुद कॉल उठाओ", "खुद से कॉल उठाओ", "आफै फोन उठाउ",
        )
        if (autoAnswerOn.any { it in norm }) return "ENABLE_AUTO_ANSWER"

        val hasCallContext = listOf("call", "phone", "कॉल", "कल", "फोन", "फ़ोन", "speaker", "स्पीकर", "mute", "म्यूट", "unmute").any { it in norm }
        if (!hasCallContext && norm !in setOf("uthao", "utha lo", "pick up", "answer", "kaato", "kaat do", "hang up", "reject", "decline", "उठाओ", "उठाउ", "काटो", "काट")) {
            return null
        }

        val speakerOff = listOf(
            "speaker off", "speaker band", "loudspeaker off", "earpiece",
            "स्पीकर ऑफ", "स्पीकर बंद", "लाउडस्पीकर बंद",
        )
        if (speakerOff.any { it in norm }) return "CALL_SPEAKER_OFF"

        val speakerOn = listOf(
            "speaker on", "speaker chalu", "loudspeaker on", "loud speaker", "on speaker", "speaker pe", "speaker par",
            "स्पीकर ऑन", "स्पीकर चालू", "स्पीकर पर", "लाउडस्पीकर",
        )
        if (speakerOn.any { it in norm }) return "CALL_SPEAKER_ON"

        val unmutePhrases = listOf("unmute call", "call unmute", "mic unmute", "unmute mic", "unmute", "अनम्यूट")
        if (unmutePhrases.any { it in norm }) return "CALL_UNMUTE"

        val mutePhrases = listOf("mute call", "call mute", "mic mute", "mute mic", "म्यूट")
        if (mutePhrases.any { it in norm }) return "CALL_MUTE"

        val answerPhrases = listOf(
            "call uthao", "call utha lo", "call utha", "phone uthao", "phone utha lo", "phone utha",
            "call pick", "pick up call", "pick up the call", "pick the call", "pick up",
            "answer call", "answer the call", "call answer", "receive call", "call receive",
            "accept call", "call accept", "uthalo", "uthao", "utha lo", "answer",
            "कॉल उठाओ", "कॉल उठा", "कॉल उठा लो", "फोन उठाओ", "फोन उठा", "फोन उठाउ", "कॉल उठाउ",
            "कल उठाउ", "फोन उठाउनुहोस्", "कॉल रिसीव", "फोन रिसीव", "कॉल उठा ले",
        )
        if (answerPhrases.any { it in norm }) return "ANSWER_CALL"

        val endPhrases = listOf(
            "call cut", "cut call", "cut the call", "call kaat", "call kat ", "call kato", "call kaato",
            "phone cut", "cut phone", "phone kaat", "phone kato", "phone kaato",
            "end call", "call end", "hang up", "hangup", "reject call", "call reject", "decline call",
            "disconnect call", "call disconnect", "call band", "phone band", "call rakh", "phone rakh",
            "kaato", "kaat do", "reject", "decline",
            "कॉल काटो", "कॉल काट दो", "कॉल काट", "कॉल कट", "फोन काटो", "फोन काट दो", "फोन काट", "फोन कट",
            "कल काट", "कॉल बंद", "फोन बंद", "फोन राख", "कॉल रख", "फोन रख दो",
        )
        if (endPhrases.any { it in norm }) return "END_CALL"

        return null
    }

    /**
     * Parses direct WhatsApp message commands across Hinglish, Hindi, Maithili, Nepali, and English:
     * returns (contactNameOrNumber, messageBody) when clearly matched.
     */
    fun parseWhatsAppMessageCommand(raw: String, assistantName: String = "Diya"): Pair<String, String>? {
        val withoutWake = stripWakePrefix(raw, assistantName)
            .ifBlank { raw }
            .replace(Regex("^(?:hey|hi|hello|are|arrey|oye|bhai|bro|suno|sun|please|pls|zara|अरे|सुनो|भाई)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        if (withoutWake.isBlank()) return null

        val patterns = listOf(
            Regex("""^(.+?)\s+(?:ko|ke|lai|को|के|लाई|लै)\s+(?:whatsapp\s+(?:par|pe|ma|me)\s+|व्हाट्सएप\s+(?:पर|पे|मा|मे)\s+)?(?:voice\s+note|message|msg|text|whatsapp|मैसेज|मेसेज|म्यासेज|संदेश)\s+(?:bhej\s+do|bhejo|bhej\s+de|bhej|bhejna|send\s+karo|send\s+kar|karo|kardo|kar\s+do|kar|likho|likh\s+do|pathau|patha\s+de|patha|भेज\s+दो|भेजो|भेज\s+दे|भेज\s+दिअ|भेज|करो|लिखो|पठाउ|पठाउनुहोस्|पठाउनुस्|पठा)\s*(?:ki|that|कि|[,:\-])*\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^(.+?)\s+(?:ko|ke|lai|को|के|लाई|लै)\s+(?:whatsapp\s+karo|whatsapp\s+kar|msg\s+karo|msg\s+bhej|message\s+karo|text\s+karo|likho|लिखो|म्यासेज\s+पठाउ|मैसेज\s+भेज)\s*(?:ki|that|कि|[,:\-])*\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^(?:send\s+(?:a\s+)?(?:whatsapp\s+)?(?:message|msg|text)\s+to|message\s+to|text\s+to|msg\s+to|whatsapp\s+to)\s+(.+?)\s*(?:,\s*|:\s*|\s+saying\s+|\s+that\s+|\s+ki\s+)(.+)$""", RegexOption.IGNORE_CASE),
        )
        for (rx in patterns) {
            val m = rx.find(withoutWake) ?: continue
            val contact = m.groupValues[1].trim().trim('"', '\'', '“', '”', '‘', '’', ',', ' ')
            val body = m.groupValues[2].trim().trim('"', '\'', '“', '”', '‘', '’', ' ')
            if (contact.isNotBlank() && body.isNotBlank()) {
                return contact to body
            }
        }
        return null
    }

    /**
     * Parses phone or WhatsApp call intents across Hindi, Hinglish, Maithili, Nepali, and English:
     * e.g. "call laga", "call lagao", "Rahul ko call laga", "isko call laga",
     * "phone laga 9876543210", "Mummy ko WhatsApp call lagao", "रामू के कॉल लगाऊ", "आमा लाई फोन गर".
     */
    fun parseCallCommand(raw: String, assistantName: String = "Diya"): CallCommandParse? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        val withoutWake = stripWakePrefix(trimmed, assistantName)
            .ifBlank { trimmed }
            .replace(Regex("^(?:hey|hi|hello|are|arrey|oye|bhai|bro|suno|sun|please|pls|zara|अरे|सुनो|भाई)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val norm = normalize(withoutWake)
        if (norm.isBlank()) return null

        // Never treat answer/cut/reject/speaker/auto-answer as dialing a new call!
        if (parseActiveCallAction(withoutWake, assistantName) != null) return null

        // Do not hijack explicit messaging/SMS requests
        if (isMessageOrSmsCommand(withoutWake)) return null

        // Ignore questions/negations/non-dialing call phrases
        val negativeOrInfoTokens = listOf(
            "mat laga", "mat kar", "nahi laga", "nahi kar", "dont call", "don't call",
            "cancel", "kiska call", "missed call", "call history", "call log", "call record",
            "call center", "kya hota", "मत लगा", "मत कर", "नहीं करना", "किसका कॉल", "मिस्ड कॉल",
        )
        if (negativeOrInfoTokens.any { it in norm }) return null

        val hasWhatsApp = "whatsapp" in norm || "whats app" in norm || "व्हाट्सएप" in norm || "वाट्सएप" in norm
        val isVideo = "video" in norm || "वीडियो" in norm
        val hasCallNoun = Regex(
            "(?:^|\\s)(?:call|calling|dial|phone|ring|कॉल|कल|फोन|फ़ोन|डायल)(?:\\s|\$)",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(norm)
        if (!hasCallNoun) return null

        val hasCallVerb = Regex(
            "(?:^|\\s)(?:lagao|laga|lagau|lagaao|lagana|lagade|lagado|lagaaide|lagwana|karo|kardo|karde|kar|karna|kr|krdo|gar|garnu|garnuhos|garnus|do|de|milao|mila|milaao|laga de|kar de|dial|ring|लगाओ|लगाऊ|लगाउ|लगा|लगाना|लगादे|लगादो|लगाइदे|लगाइदेउ|मिलाइदेउ|करो|करदो|कर|करना|कर दे|मिलाओ|मिला|मिलाना|डायल|गर|गर्नु|गर्नुहोस्|गर्नुस्|दिअ)(?:\\s|\$)",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(norm)
        val startsWithCallOrDial = Regex(
            "^(?:call|dial|phone|ring|whatsapp|कॉल|कल|डायल|फोन|फ़ोन|व्हाट्सएप)\\b",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(norm)
        val hasRecipientMarker = Regex(
            "(?:^|\\s)(?:ko|ka|ke|ki|lai|pe|par|to|को|का|के|की|लाई|लै|पे|पर)\\s+(?:whatsapp\\s+|video\\s+|voice\\s+)?(?:call|phone|dial|कॉल|कल|फोन|फ़ोन|डायल)",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(norm)

        // Require clear calling phrasing and reasonable command length (avoid matching long conversational paragraphs)
        val words = norm.split(" ").filter { it.isNotBlank() }
        if (words.size > 12) return null
        if (!hasCallVerb && !startsWithCallOrDial && !hasRecipientMarker) return null
        // Bare single word "phone" alone shouldn't trigger dialing; "call" + verb or target should.
        if (words.size == 1 && norm in setOf("phone", "फोन", "फ़ोन")) return null

        val pronouns = setOf("isko", "usko", "use", "unhe", "unhein", "unko", "him", "her", "them", "इसको", "उसको", "उसे", "उन्हें", "उनको")
        val stopWords = buildSet {
            addAll(
                listOf(
                    "call", "calling", "phone", "dial", "ring", "laga", "lagao", "lagau", "lagaao", "lagana",
                    "lagade", "lagado", "lagaaide", "lagwana", "karo", "kardo", "karde", "kar", "karna", "kr", "krdo",
                    "gar", "garnu", "garnuhos", "garnus", "lai",
                    "do", "de", "milao", "mila", "milaao", "number", "numbar", "nambar", "no",
                    "whatsapp", "whats", "app", "wa", "video", "voice", "audio", "par", "pe", "me",
                    "ko", "se", "ka", "ke", "ki", "to", "for", "please", "pls", "abhi", "jaldi",
                    "zara", "ek", "bhai", "bro", "yaar", "sir", "are", "arrey", "oye", "hey", "hi", "hello",
                    "कॉल", "कल", "फोन", "फ़ोन", "डायल", "लगाओ", "लगाऊ", "लगाउ", "लगा", "लगाना", "लगादे", "लगादो", "लगाइदे", "लगाइदेउ", "मिलाइदेउ",
                    "करो", "करदो", "करदे", "कर", "करना", "दो", "दे", "दिअ", "मिलाओ", "मिला", "मिलाना",
                    "गर", "गर्नु", "गर्नुहोस्", "गर्नुस्", "लाई", "लै",
                    "नंबर", "व्हाट्सएप", "वाट्सएप", "वीडियो", "वॉइस", "ऑडियो", "पे", "पर", "में",
                    "को", "से", "का", "के", "की", "प्लीज", "अभी", "जल्दी", "जरा", "एक", "भाई", "अरे",
                ),
            )
            addAll(nameVariants(assistantName))
        }

        // Preserve '+' and digits when extracting phone numbers cleanly
        val rawTokens = withoutWake
            .replace(Regex("[,?!.|]+"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val onlyPronoun = rawTokens.any { it.lowercase() in pronouns } &&
            rawTokens.none { tok ->
                val l = tok.lowercase()
                l !in stopWords && l !in pronouns
            }

        val cleanedTargetTokens = rawTokens.filter { tok ->
            val l = tok.lowercase()
            l !in stopWords && l !in pronouns
        }
        val cleanTarget = cleanedTargetTokens.joinToString(" ").trim()
        return CallCommandParse(
            isWhatsApp = hasWhatsApp,
            isVideo = isVideo,
            target = cleanTarget,
            isPronounTarget = onlyPronoun,
        )
    }

    fun isCallIntentPhrase(raw: String, assistantName: String = "Diya"): Boolean =
        parseCallCommand(raw, assistantName) != null

    data class CompoundMessageCallParse(
        val target: String,
        val messageBody: String,
        val isWhatsAppCall: Boolean = false,
        val isPronounTarget: Boolean = false,
    )

    data class EmailCommandParse(
        val recipient: String,
        val subject: String,
        val body: String,
        val isPronounTarget: Boolean = false,
    )

    data class AppPromptTaskParse(
        val appName: String,
        val prompt: String,
        val shouldDownload: Boolean = false,
    )

    /**
     * Parses compound requests like:
     * - "usko hi likh ke call laga"
     * - "Ravi ko hi bhej ke call laga"
     * - "रवि को हाय लिख के कॉल लगा"
     * - "उसको हाय बोल के फोन लगा"
     */
    fun parseCompoundMessageAndCall(raw: String, assistantName: String = "Diya"): CompoundMessageCallParse? {
        val withoutWake = stripWakePrefix(raw, assistantName)
            .ifBlank { raw }
            .replace(Regex("^(?:hey|hi|hello|are|arrey|oye|bhai|bro|suno|sun|please|pls|zara|अरे|सुनो|भाई)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val norm = normalize(withoutWake)
        val hasCall = Regex("(?:call|phone|dial|कॉल|कल|फोन|फ़ोन|डायल)").containsMatchIn(norm)
        val hasMsgVerb = Regex("(?:likh\\s*ke|likhkar|likh\\s*kar|bhej\\s*ke|bhejkar|bhej\\s*kar|bol\\s*ke|msg\\s*karke|message\\s*karke|message\\s*bhej\\s*ke|likh\\s*aur|bhej\\s*aur|लिख\\s*के|लिखकर|भेज\\s*के|भेजकर|बोल\\s*के|मैसेज\\s*करके|लिख\\s*और|भेज\\s*और)").containsMatchIn(norm)
        if (!hasCall || !hasMsgVerb) return null

        val isWaCall = "whatsapp call" in norm || "व्हाट्सएप कॉल" in norm
        val pronounSet = setOf("usko", "isko", "use", "unhe", "unhein", "unko", "him", "her", "them", "उसको", "इसको", "उसे", "उन्हें", "उनको", "ओकरा")

        val rxList = listOf(
            Regex("""^(.+?)\s+(?:ko|ke|lai|को|के|लाई|लै)\s+(.+?)\s+(?:likh\s*ke|likhkar|likh\s*kar|bhej\s*ke|bhejkar|bhej\s*kar|bol\s*ke|msg\s*karke|message\s*karke|message\s*bhej\s*ke|likh\s*aur|bhej\s*aur|लिख\s*के|लिखकर|भेज\s*के|भेजकर|बोल\s*के|मैसेज\s*करके|लिख\s*और|भेज\s*और)\s+.*(?:call|phone|dial|कॉल|कल|फोन|फ़ोन)""", RegexOption.IGNORE_CASE),
            Regex("""^(usko|isko|use|unhe|unhein|unko|उसको|इसको|उसे|उन्हें|उनको|ओकरा)\s+(.+?)\s+(?:likh\s*ke|likhkar|likh\s*kar|bhej\s*ke|bhejkar|bhej\s*kar|bol\s*ke|लिख\s*के|लिखकर|भेज\s*के|भेजकर|बोल\s*के)\s+.*(?:call|phone|dial|कॉल|कल|फोन|फ़ोन)""", RegexOption.IGNORE_CASE),
        )
        for (rx in rxList) {
            val m = rx.find(withoutWake) ?: continue
            val rawTarget = m.groupValues[1].trim().trim('"', '\'', ',', ' ')
            val rawBody = m.groupValues[2].trim()
                .replace(Regex("""^(?:message|msg|text|whatsapp\s+par|whatsapp\s+pe|whatsapp|मैसेज|मेसेज)\s+""", RegexOption.IGNORE_CASE), "")
                .trim('"', '\'', '“', '”', ',', ' ')
            if (rawTarget.isNotBlank() && rawBody.isNotBlank()) {
                val isPron = rawTarget.lowercase() in pronounSet
                return CompoundMessageCallParse(
                    target = if (isPron) "" else rawTarget,
                    messageBody = rawBody,
                    isWhatsAppCall = isWaCall,
                    isPronounTarget = isPron,
                )
            }
        }
        return null
    }

    /**
     * Parses email compose & auto-send commands:
     * e.g. "shivam@gmail.com ko email bhej kal milte hain"
     *      "Rahul ko mail bhejo Meeting|Kal 10 baje meeting hai"
     */
    fun parseEmailCommand(raw: String, assistantName: String = "Diya"): EmailCommandParse? {
        val withoutWake = stripWakePrefix(raw, assistantName)
            .ifBlank { raw }
            .replace(Regex("^(?:hey|hi|hello|are|arrey|oye|bhai|bro|suno|sun|please|pls|zara|अरे|सुनो|भाई)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val norm = normalize(withoutWake)
        val hasEmailWord = Regex("(?:email|e mail|gmail|mail|ईमेल|जीमेल|मेल)").containsMatchIn(norm)
        if (!hasEmailWord) return null
        val hasSendVerb = Regex("(?:bhej|bhejo|bhej\\s+do|send|likh|likho|compose|karo|kar\\s+do|भेज|भेजो|लिख|लिखो|सेंड|पठा)").containsMatchIn(norm)
        if (!hasSendVerb) return null

        val pronounSet = setOf("usko", "isko", "use", "unhe", "unhein", "unko", "him", "her", "them", "उसको", "इसको", "उसे", "उन्हें", "उनको", "ओकरा")
        val rxList = listOf(
            Regex("""^([A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,})\s+(?:ko|pe|par|to|को|पे|पर)\s+(?:e-?mail|gmail|mail|ईमेल|जीमेल|मेल)\s+(?:bhej\s*do|bhejo|bhej|send\s+karo|send|likho|likh\s*do|karo|भेज\s*दो|भेजो|भेज|लिखो|सेंड\s*करो)\s*(?:ki|that|कि|[,:\-])*\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^(usko|isko|use|unhe|unhein|unko|उसको|इसको|उसे|उन्हें|उनको|ओकरा)\s+(?:e-?mail|gmail|mail|ईमेल|जीमेल|मेल)\s+(?:bhej\s*do|bhejo|bhej|send\s+karo|send|likho|likh\s*do|karo|भेज\s*दो|भेजो|भेज|लिखो|सेंड\s*करो|पठाउ)\s*(?:ki|that|कि|[,:\-])*\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^(.+?)\s+(?:ko|ke|ki|pe|par|lai|को|के|की|पे|पर|लाई)\s+(?:e-?mail|gmail|mail|ईमेल|जीमेल|मेल)\s+(?:bhej\s*do|bhejo|bhej|send\s+karo|send|likho|likh\s*do|karo|भेज\s*दो|भेजो|भेज|लिखो|सेंड\s*करो|पठाउ)\s*(?:ki|that|कि|[,:\-])*\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^(?:send|write|compose)\s+(?:an?\s+)?(?:e-?mail|gmail|mail)\s+to\s+(.+?)\s*(?:,\s*|:\s*|\s+saying\s+|\s+body\s+|\s+that\s+)(.+)$""", RegexOption.IGNORE_CASE),
        )
        for (rx in rxList) {
            val m = rx.find(withoutWake) ?: continue
            val rawRecipient = m.groupValues[1].trim().trim('"', '\'', ',', ' ')
            val rawPayload = m.groupValues[2].trim().trim('"', '\'', '“', '”', ' ')
            if (rawRecipient.isBlank() || rawPayload.isBlank()) continue
            val parts = rawPayload.split("|", limit = 2)
            val subj = if (parts.size == 2) parts[0].trim() else ""
            val body = if (parts.size == 2) parts[1].trim() else rawPayload
            val isPron = rawRecipient.lowercase() in pronounSet
            return EmailCommandParse(
                recipient = if (isPron) "" else rawRecipient,
                subject = subj,
                body = body,
                isPronounTarget = isPron,
            )
        }
        return null
    }

    /**
     * Parses commands asking Diya to open ANY app (ChatGPT, Claude, Gemini, Perplexity, Chrome, Telegram, Instagram, Notes, etc.),
     * type a prompt/message, press Send automatically, and optionally tap Download.
     */
    fun parseAppPromptTask(raw: String, assistantName: String = "Diya"): AppPromptTaskParse? {
        val withoutWake = stripWakePrefix(raw, assistantName)
            .ifBlank { raw }
            .replace(Regex("^(?:hey|hi|hello|are|arrey|oye|bhai|bro|suno|sun|please|pls|zara|अरे|सुनो|भाई)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val norm = normalize(withoutWake)
        val shouldDownload = Regex("(?:download|save\\s+kar|डाउनलोड|सेव\\s+कर)").containsMatchIn(norm)

        val knownApps = listOf(
            "chatgpt" to "ChatGPT",
            "chat gpt" to "ChatGPT",
            "चैटजीपीटी" to "ChatGPT",
            "claude" to "Claude",
            "क्लॉड" to "Claude",
            "perplexity" to "Perplexity",
            "gemini" to "Gemini",
            "जेमिनी" to "Gemini",
            "chrome" to "Chrome",
            "क्रोम" to "Chrome",
            "telegram" to "Telegram",
            "टेलीग्राम" to "Telegram",
            "instagram" to "Instagram",
            "इंस्टाग्राम" to "Instagram",
            "notes" to "Notes",
            "नोट्स" to "Notes",
            "play store" to "Play Store",
            "प्ले स्टोर" to "Play Store",
        )
        val matchedApp = knownApps.firstOrNull { (k, _) -> k in norm } ?: return null
        val appAlias = matchedApp.second
        val hasActionVerb = Regex("(?:khol|open|me|mein|par|pe|likh|bhej|send|type|prompt|puch|pooch|search|download|save|खोल|में|पर|पे|लिख|भेज|सेंड|टाइप|पूछ|सर्च|डाउनलोड)").containsMatchIn(norm)
        if (!hasActionVerb) return null

        val rxList = listOf(
            Regex("""(?:open\s+|khol\s*(?:ke|kar|karke|कर|के)?\s*)?(?:chatgpt|chat\s*gpt|चैटजीपीटी|claude|क्लॉड|perplexity|gemini|जेमिनी|chrome|क्रोम|telegram|टेलीग्राम|instagram|इंस्टाग्राम|notes|नोट्स|play\s*store|प्ले\s*स्टोर)\s+(?:ko\s+)?(?:khol\s*(?:ke|kar|karke|कर|के)?|open\s*(?:and|karke)?|me|mein|par|pe|में|पर|पे|खोल\s*(?:के|कर|करके)?)\s*(?:usme|isme|usmein|ismein|उसमें|इसमें)?\s*(?:prompt\s+)?(?:likh\s*(?:ke|kar|karke|कर|के)?|type\s*(?:kar|karke|कर)?|bhej|send|puch|pooch|search|download|save|लिख\s*(?:के|कर|करके)?|भेज|सेंड|पूछ|सर्च|डाउनलोड)?\s*[:,\-]?\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^open\s+(?:chatgpt|chat\s*gpt|claude|perplexity|gemini|chrome|telegram|instagram|notes|play\s*store)\s+and\s+(?:ask|type|write|send|search|download)\s+(.+)$""", RegexOption.IGNORE_CASE),
        )
        for (rx in rxList) {
            val m = rx.find(withoutWake) ?: continue
            val cleanedPrompt = m.groupValues[1]
                .replace(Regex("""\s*(?:aur|and|और)\s*(?:send|bhej|submit|download|save|सेंड|भेज|डाउनलोड)\s*(?:kar\s*do|karo|karde|kar|de|do|कर\s*दो|करो|कर)?\s*$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s*(?:likh\s*ke|likhkar|likh\s*kar|type\s*karke|लिख\s*के|लिखकर)\s*(?:send|bhej|submit|सेंड|भेज)?\s*(?:kar\s*do|karo|karde|kar|de|do|कर\s*दो|करो|कर)?\s*$""", RegexOption.IGNORE_CASE), "")
                .trim('"', '\'', '“', '”', ',', ' ', '.')
            if (cleanedPrompt.length >= 2) {
                return AppPromptTaskParse(
                    appName = appAlias,
                    prompt = cleanedPrompt,
                    shouldDownload = shouldDownload,
                )
            }
        }
        return null
    }

    enum class StopCommand {
        NONE,
        STOP_ONLY,
        STOP_AND_BACK,
    }

    /**
     * Ultra-fast pre-LLM reflex detector for stop/abort/back commands spoken in
     * English, Hinglish, or Hindi (Devanagari). Guards hardware stop phrases like
     * "gaana band karo", "alarm band", "recording stop", "torch band", "call cut".
     */
    fun parseStopOrBackCommand(raw: String, assistantName: String = "Diya"): StopCommand {
        val withoutWake = stripWakePrefix(raw, assistantName)
            .ifBlank { raw }
            .replace(Regex("^(?:hey|hi|hello|are|arrey|abe|oye|bhai|bro|yaar|suno|please|pls|zara|saala|sala|अरे|अबे|ओये|भाई|यार|सुनो|जरा|साला)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(?:hey|hi|hello|are|arrey|abe|oye|bhai|bro|yaar|suno|please|pls|zara|saala|sala|अरे|अबे|ओये|भाई|यार|सुनो|जरा|साला)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val norm = normalize(withoutWake)
        if (norm.isBlank()) return StopCommand.NONE

        // Never hijack explicit media/hardware/call/recording controls as screen-task stop
        val guardedTopics = listOf(
            "gaana", "gana", "music", "song", "alarm", "timer", "stopwatch",
            "torch", "flashlight", "wifi", "bluetooth", "hotspot", "airplane",
            "recording", "screen record", "video", "call", "phone", "auto answer",
            "गाना", "म्यूजिक", "अलार्म", "टाइमर", "स्टॉपवॉच", "टॉर्च", "फ्लैशलाइट",
            "रिकॉर्डिंग", "कॉल", "फोन", "फ़ोन", "ऑटो आंसर",
        )
        if (guardedTopics.any { it in norm }) return StopCommand.NONE

        val stopExact = setOf(
            "ruk", "ruk ja", "ruk jao", "ruk jaa", "ruko", "ruko yaar", "ruko bhai",
            "stop", "stop it", "stop now", "stop clicking", "stop tapping", "stop task",
            "abort", "cancel", "halt", "freeze", "quiet", "chup", "chup raho",
            "bas", "bas kar", "bas karo", "bas ab", "band kar", "band karo",
            "chhod de", "chhod do", "chodo", "rehne de", "rahne de",
            "mat click kar", "mat click karo", "click mat kar", "click mat karo",
            "mat tip", "mat tipa", "tipna band kar", "tipna band karo",
            "mat daba", "dabana band kar", "mat chhu", "stop speaking",
            "रुक", "रुक जा", "रुक जाओ", "रुको", "रुको यार", "रुको भाई", "स्टॉप",
            "बंद कर", "बंद करो", "बस", "बस कर", "बस करो", "चुप", "चुप रहो",
            "छोड़ दे", "छोड़ दो", "छोड़ो", "रहने दे", "मत क्लिक कर", "मत क्लिक करो",
            "क्लिक मत कर", "क्लिक मत करो", "मत टिप", "टिपना बंद कर", "टिपना बंद करो",
            "रोको", "रोक दे", "रोक दो", "अब रुक", "अभी रुक जा",
        )
        val hasStopKeyword = norm in stopExact || Regex(
            """\b(?:ruk\s*ja(?:o|a)?|ruko|stop\s+(?:it|now|this|clicking|tapping|doing|that|task|automation)|mat\s+(?:click|tap|tip|daba)|(?:click|tap|tip|tipna|dabana)\s+(?:mat|band)|band\s+kar(?:o|de|do)?|bas\s+kar(?:o|de|do)?|chhod\s*(?:de|do)|chodo|abort|cancel\s+(?:it|this|task)|rok\s*(?:de|do|o))\b""",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(norm) || listOf(
            "रुक जा", "रुक जाओ", "रुको", "रोक दे", "रोक दो", "रोको",
            "मत क्लिक", "क्लिक मत", "मत टिप", "टिपना बंद", "बंद कर", "बस कर", "छोड़ दे",
        ).any { it in norm }

        val hasBackKeyword = Regex(
            """\b(?:back|go\s*back|back\s*(?:ho|ja|jao|kar|karo|aa|aao)|peeche|piche|wapas|vapas)\b""",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(norm) || listOf(
            "बैक", "पीछे", "वापस", "वापिस",
        ).any { it in norm }

        // Do not accidentally catch long unrelated sentences containing "back" or "stop"
        val wordCount = norm.split(" ").count { it.isNotBlank() }
        if (hasStopKeyword && wordCount <= 10) {
            return if (hasBackKeyword) StopCommand.STOP_AND_BACK else StopCommand.STOP_ONLY
        }
        return StopCommand.NONE
    }

    /**
     * Returns true when a spoken utterance looks like a device/assistant action command
     * so Diya NEVER hijacks it as an implicit chat reply to a recent notification.
     */
    fun looksLikeAssistantCommand(raw: String, assistantName: String = "Diya"): Boolean {
        if (parseStopOrBackCommand(raw, assistantName) != StopCommand.NONE) return true
        if (parseUiNavigationCommand(raw, assistantName) != null) return true
        if (parseActiveCallAction(raw, assistantName) != null) return true
        if (parseCompoundMessageAndCall(raw, assistantName) != null) return true
        if (parseEmailCommand(raw, assistantName) != null) return true
        if (parseAppPromptTask(raw, assistantName) != null) return true
        if (isCallIntentPhrase(raw, assistantName)) return true
        if (parseWhatsAppMessageCommand(raw, assistantName) != null) return true
        if (isWakePhrase(raw, assistantName) || isSleepPhrase(raw, assistantName)) return true
        val lower = normalize(raw)
        if (lower.isBlank()) return false
        val commandKeywords = listOf(
            "call", "dial", "phone", "कॉल", "कल", "फोन", "फ़ोन", "डायल",
            "uthao", "utha", "kaato", "kaat", "cut", "answer", "reject", "decline", "hang up", "speaker", "auto answer",
            "उठाओ", "उठाउ", "काटो", "काट", "स्पीकर",
            "whatsapp", "व्हाट्सएप", "message", "msg", "मैसेज", "मेसेज", "म्यासेज", "संदेश", "sms", "voice note", "email", "gmail", "mail", "ईमेल", "जीमेल", "मेल", "पठाउ", "पठा",
            "flashlight", "torch", "टॉर्च", "फ्लैशलाइट",
            "timer", "टाइमर", "alarm", "अलार्म", "stopwatch", "स्टॉपवॉच",
            "reminder", "रिमाइंडर", "yaad rakh", "remember", "याद रख",
            "youtube", "यूट्यूब", "open ", "khol", "खोल",
            "gaana", "gana", "music", "song", "गाना", "म्यूजिक", "bajao", "बजाओ",
            "volume", "वॉल्यूम", "awaaz", "आवाज़", "mute", "unmute", "silent", "vibrate", "ringer",
            "wifi", "bluetooth", "hotspot", "airplane", "battery", "location", "settings", "सेटिंग",
            "browser", "website", "वेबसाइट", "screenshot", "स्क्रीनशॉट", "screen record", "रिकॉर्ड",
            "camera", "कैमरा", "calculator", "calendar", "maps", "navigate",
            "ruko", "ruk ja", "ruk", "रुक", "रुक जा", "chup", "band kar", "band karo", "stop", "mat click", "mat tip", "back ho", "wapas", "notification", "नोटिफिकेशन",
            "chatgpt", "chat gpt", "चैटजीपीटी", "claude", "perplexity", "telegram", "instagram", "download", "डाउनलोड",
            "generate image", "image banao", "photo banao",
        )
        return commandKeywords.any { it in lower }
    }

    sealed class UiNavCommand {
        data class ScrollSequence(val steps: List<String>) : UiNavCommand() // each item is "DOWN" or "UP"
        data class ClickTarget(val target: String) : UiNavCommand()
        data class GlobalNav(val action: String) : UiNavCommand() // "BACK", "HOME", "RECENTS"
    }

    /**
     * Ultra-fast local parser for scroll/swipe/navigation/click commands including repeated chains
     * like "scroll down up up up down", "3 baar scroll down", "upar", "neeche", "OK click kar", "back", "home".
     */
    fun parseUiNavigationCommand(raw: String, assistantName: String = "Diya"): UiNavCommand? {
        val withoutWake = stripWakePrefix(raw, assistantName)
            .ifBlank { raw }
            .replace(Regex("^(?:hey|hi|hello|are|arrey|oye|bhai|bro|suno|please|pls|zara|अरे|सुनो|भाई|जरा)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val norm = normalize(withoutWake)
        if (norm.isBlank()) return null

        // 1) Pure global nav commands
        if (norm in setOf(
                "back", "go back", "back ho", "back ja", "back jao", "back kar", "back karo",
                "piche", "peeche", "piche jao", "peeche jao", "peeche ho", "peeche ja", "piche ho", "piche hat",
                "wapas", "wapas ja", "wapas jao", "wapas aa", "wapas aao", "vapas", "vapas jao",
                "पीछे", "बैक", "पीछे जाओ", "पीछे हट", "बैक हो", "बैक जाओ", "वापस", "वापस जाओ", "वापस आओ",
            )
        ) {
            return UiNavCommand.GlobalNav("BACK")
        }
        if (norm in setOf("home", "go home", "home screen", "home jao", "होम", "होम स्क्रीन")) {
            return UiNavCommand.GlobalNav("HOME")
        }
        if (norm in setOf("recents", "recent apps", "recent", "रीसेंट")) {
            return UiNavCommand.GlobalNav("RECENTS")
        }

        // 2) Explicit click / tap target commands ("click OK", "tap Save draft", "save draft par click kar de", "सेव ड्राफ्ट पे क्लिक कर दे", "पोस्ट पे क्लिक कर दे")
        val trailingVerbs = """(?:kar\s*de|kar\s*do|karde|kardo|karo|kar|de|do|कर\s*दे|कर\s*दो|करदे|करदो|करो|कर|दे|दो)"""
        val clickAfterRx = Regex(
            """^(?:click|tap|press|daba|dabao|touch|क्लिक|टैप|दबाओ|दबा|टच)\s+(?:on\s+|par\s+|pe\s+|per\s+|पर\s+|पे\s+)?(.+?)(?:\s+(?:button|btn|option|wala|wali|बटन|ऑप्शन|वाला|वाली))?(?:\s+$trailingVerbs)?$""",
            RegexOption.IGNORE_CASE,
        )
        val clickBeforeRx = Regex(
            """^(.+?)(?:\s+(?:wala|wali|button|btn|option|वाला|वाली|बटन|ऑप्शन))?\s+(?:par|pe|per|पर|पे)\s+(?:click|tap|press|daba|dabao|touch|क्लिक|टैप|दबाओ|दबा|टच)(?:\s+$trailingVerbs)?$""",
            RegexOption.IGNORE_CASE,
        )
        val clickDirectRx = Regex(
            """^(.+?)(?:\s+(?:wala|wali|button|btn|option|वाला|वाली|बटन|ऑप्शन))?\s+(?:click|tap|press|daba|dabao|क्लिक|टैप|दबाओ|दबा)(?:\s+$trailingVerbs)?$""",
            RegexOption.IGNORE_CASE,
        )
        val clickTargetMatch = clickAfterRx.find(withoutWake)
            ?: clickBeforeRx.find(withoutWake)
            ?: clickDirectRx.find(withoutWake)
        if (clickTargetMatch != null) {
            val tgt = clickTargetMatch.groupValues[1]
                .replace(Regex("""(?:^|\s+)(?:button|btn|option|wala|wali|par|pe|per|on|kar|karo|karde|do|de|बटन|ऑप्शन|वाला|वाली|पर|पे|कर|करो|करदे|दो|दे)(?=\s|$)""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ")
                .trim('"', '\'', '“', '”', ',', '.', '!', '?', ' ')
            val bad = setOf("it", "this", "that", "up", "down", "back", "home", "scroll", "swipe", "ये", "यह", "वो", "इस", "उस", "is", "us")
            if (tgt.length >= 2 && tgt.lowercase() !in bad && "call" !in norm && "कॉल" !in norm) {
                return UiNavCommand.ClickTarget(tgt)
            }
        }

        // 3) Single or repeated scroll commands ("scroll down", "scroll down up up up down", "3 baar scroll down", "upar")
        val countRx = Regex("""(\d+)\s*(?:baar|times?|time|बार)\s*(?:scroll\s+|swipe\s+|स्क्रॉल\s*)?(down|up|neeche|niche|upar|oopar|नीचे|ऊपर)""", RegexOption.IGNORE_CASE)
        countRx.find(norm)?.let { m ->
            val cnt = (m.groupValues[1].toIntOrNull() ?: 1).coerceIn(1, 8)
            val dir = if (m.groupValues[2].lowercase() in setOf("up", "upar", "oopar", "ऊपर")) "UP" else "DOWN"
            return UiNavCommand.ScrollSequence(List(cnt) { dir })
        }

        val tokens = norm.split(" ").filter { it.isNotBlank() }
        val filler = setOf("scroll", "swipe", "स्क्रॉल", "स्वाइप", "kar", "karo", "karde", "do", "de", "please", "pls", "zara", "thoda", "aur", "and", "then", "phir", "कर", "करो", "कर दो", "थोड़ा", "और", "फिर", "थोडा")
        val downToks = setOf("down", "neeche", "niche", "नीचे", "डाउन")
        val upToks = setOf("up", "upar", "oopar", "ऊपर", "अप")
        val steps = mutableListOf<String>()
        var allNav = true
        for (t in tokens) {
            when {
                t in downToks -> steps += "DOWN"
                t in upToks -> steps += "UP"
                t in filler -> Unit
                else -> {
                    allNav = false
                    break
                }
            }
        }
        if (allNav && steps.isNotEmpty()) {
            return UiNavCommand.ScrollSequence(steps.take(10))
        }
        return null
    }
}
