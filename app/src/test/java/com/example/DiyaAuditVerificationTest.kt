package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.DiyaAiEngine
import com.example.ai.UnlimitedNeuralTts
import com.example.automation.DiyaActionExecutor
import com.example.voice.DiyaWakeSleepHelper
import com.example.data.LocalAppConfig
import com.example.data.LocalServerPreferences
import com.example.data.PersonaMode
import com.example.data.TtsEngineMode
import com.example.engines.NativeEngineHub
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiyaAuditVerificationTest {

    @Test
    fun all14PersonaModesAndPromptInjection() {
        val ai = DiyaAiEngine()
        assertEquals(14, PersonaMode.entries.size)

        val expectedLabels = listOf(
            "Normal", "Balanced", "Natural", "Friendly", "Professional",
            "Funny", "Companion", "GF", "Mom", "Teacher",
            "Developer", "Hungry", "Nautanki", "Custom",
        )
        assertEquals(expectedLabels, PersonaMode.entries.map { it.label })

        val customCfg = LocalAppConfig(
            personaMode = PersonaMode.CUSTOM.name,
            customPersonaPrompt = "Speak like a crisp pirate captain",
        )
        val sysPrompt = ai.buildSystemPrompt(customCfg, emptyList(), emptyList(), emptyList())
        val livePrompt = ai.buildLiveChatInstruction(customCfg)
        assertTrue(sysPrompt.contains("Speak like a crisp pirate captain"))
        assertTrue(livePrompt.contains("Speak like a crisp pirate captain"))

        val nautankiCfg = LocalAppConfig(personaMode = PersonaMode.NAUTANKI.name)
        val nautankiInstr = ai.buildPersonaInstruction(nautankiCfg)
        assertTrue(nautankiInstr.contains("Nautanki"))
        assertTrue(ai.buildSystemPrompt(nautankiCfg, emptyList(), emptyList(), emptyList()).contains("Nautanki"))
        println("AUDIT_PERSONA_OK: count=${PersonaMode.entries.size} nautanki='$nautankiInstr'")
    }

    @Test
    fun liveClockGroundingIsInjected() {
        val ai = DiyaAiEngine()
        val fixedClock = ai.buildCurrentClockString(Date(1797739560000L))
        assertTrue(fixedClock.matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2} \\w+")))

        val cfg = LocalAppConfig()
        val sysPrompt = ai.buildSystemPrompt(cfg, emptyList(), emptyList(), emptyList())
        val livePrompt = ai.buildLiveChatInstruction(cfg)
        assertTrue(sysPrompt.contains("Current Real-Time & Date:"))
        assertTrue(livePrompt.contains("Current Real-Time & Date:"))
        println("AUDIT_CLOCK_OK: sample='$fixedClock'")
    }

    @Test
    fun whatsappContactMatchingRejectsSurnameCollision() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hub = NativeEngineHub(context)
        val exec = DiyaActionExecutor(context, hub)

        val exact = exec.scoreContactNameMatch("Vishal Yadav", "Vishal Yadav")
        val kamlesh = exec.scoreContactNameMatch("Vishal Yadav", "Kamlesh Yadav")
        val devanagari = exec.scoreContactNameMatch("विशाल यादव", "Vishal Yadav")

        println("AUDIT_CONTACT_OK: exact=$exact, kamlesh=$kamlesh, devanagari=$devanagari")
        assertEquals(1.0, exact, 0.001)
        assertTrue("Expected Kamlesh Yadav to be rejected (< 0.56) for Vishal Yadav, got $kamlesh", kamlesh < 0.56)
        assertTrue("Expected Devanagari 'विशाल यादव' to match 'Vishal Yadav' (>= 0.85), got $devanagari", devanagari >= 0.85)
    }

    @Test
    fun whatsappMessagePreambleCleaning() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hub = NativeEngineHub(context)
        val exec = DiyaActionExecutor(context, hub)

        val c1 = exec.cleanWhatsAppMessageParts("Vishal Yadav", "Vishal Yadav ko message bhej hi bro")
        val c2 = exec.cleanWhatsAppMessageParts("Vishal Yadav ko message bhej hi bro", "")
        val c3 = exec.cleanWhatsAppMessageParts("Send a message to Vishal Yadav, 'Hi bro'", "")
        val c4 = exec.cleanWhatsAppMessageParts("राहुल को मैसेज भेज भाई कहाँ हो", "")

        println("AUDIT_PREAMBLE_OK: c1=$c1, c2=$c2, c3=$c3, c4=$c4")
        assertEquals("Vishal Yadav" to "hi bro", c1)
        assertEquals("Vishal Yadav" to "hi bro", c2)
        assertEquals("Vishal Yadav" to "Hi bro", c3)
        assertEquals("राहुल" to "भाई कहाँ हो", c4)
    }

    @Test
    fun multilingualLocaleSelection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hub = NativeEngineHub(context)
        val ai = DiyaAiEngine()

        val ja = hub.pickNaturalTargetLocale("こんにちは", "Japanese")
        val es = hub.pickNaturalTargetLocale("Hola amigo", "Spanish")
        val en = hub.pickNaturalTargetLocale("Hello there", "English")
        val hi = hub.pickNaturalTargetLocale("नमस्ते दोस्त", "Hindi")
        val mai = hub.pickNaturalTargetLocale("प्रणाम कका", "Maithili")
        val langInstr = ai.buildLanguageInstruction("Maithili")

        println("AUDIT_LANG_OK: ja=$ja, es=$es, en=$en, hi=$hi, mai=$mai")
        assertEquals(Locale.JAPAN, ja)
        assertEquals("es", es.language)
        assertEquals("en", en.language)
        assertEquals("hi", hi.language)
        assertEquals("hi", mai.language)
        assertTrue(langInstr.contains("Maithili"))
        assertTrue(langInstr.contains("Japanese"))
    }

    @Test
    fun reactBabelSanitizerStripsMultilineImportsAndDestructuring() {
        val ai = DiyaAiEngine()
        val raw = """
            import React, {
                useState,
                useEffect
            } from 'react';
            import { Sparkles } from 'lucide-react';
            const {
                useState,
                useEffect
            } = React;
            export default function App() {
                return <div>Hello</div>;
            }
        """.trimIndent()

        val sanitized = ai.sanitizeReactSourceForBabel(raw)
        println("AUDIT_BABEL_SANITIZE_OK: $sanitized")
        assertFalse(sanitized.contains("import "))
        assertFalse(sanitized.contains("= React;"))
        assertFalse(sanitized.contains("export default"))
        assertTrue(sanitized.contains("function App()"))
    }

    @Test
    fun unlimitedFemaleNeuralTtsVoiceSelectionAndChunking() {
        val hiSpec = UnlimitedNeuralTts.pickVoiceSpec("नमस्ते दोस्त, कैसे हो?", "maya_Sulafat", "Hindi")
        val enSpec = UnlimitedNeuralTts.pickVoiceSpec("Good morning, how can I help you today?", "maya_Sulafat", "English")
        val neSpec = UnlimitedNeuralTts.pickVoiceSpec("तिमी कस्तो छौ?", "friday_Leda", "Nepali")
        val autoHinglish = UnlimitedNeuralTts.pickVoiceSpec("Bhai abhi kya kaam hai bolo", "maya_Sulafat", "Auto")
        val autoEnglish = UnlimitedNeuralTts.pickVoiceSpec("Opening your calendar right away", "maya_Sulafat", "Auto")
        val venomSpec = UnlimitedNeuralTts.pickVoiceSpec("नमस्ते बॉस", "venom_Charon", "Hindi")

        assertEquals("hi-IN-SwaraNeural" to "hi", hiSpec)
        assertEquals("en-IN-NeerjaNeural" to "en-in", enSpec)
        assertEquals("ne-NP-HemkalaNeural" to "ne", neSpec)
        assertEquals("hi-IN-SwaraNeural" to "hi", autoHinglish)
        assertEquals("en-IN-NeerjaNeural" to "en-in", autoEnglish)
        assertEquals("hi-IN-MadhurNeural" to "hi", venomSpec)

        val cleaned = UnlimitedNeuralTts.sanitizeForSpeech("**Hello** `world` https://example.com #ai")
        assertEquals("Hello world link ai", cleaned)

        val longText = "नमस्ते दोस्त। आज मौसम बहुत अच्छा है और मैं आपकी हर मदद करने के लिए तैयार हूँ। " +
            "बताओ क्या काम करना है, मैं तुरंत ब्राउज़र खोलकर या व्हाट्सएप मैसेज भेजकर मदद कर सकती हूँ।"
        val chunks = UnlimitedNeuralTts.splitIntoTtsChunks(longText, maxLen = 80)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.length <= 80 })

        val fakeMp3ChunkWithId3 = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0, 0, 4, 1, 2, 3, 4, 0xFF.toByte(), 0xFB.toByte())
        assertEquals(14, UnlimitedNeuralTts.findMp3AudioStartAfterId3(fakeMp3ChunkWithId3))
        assertEquals(0, UnlimitedNeuralTts.findMp3AudioStartAfterId3(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte())))

        println("AUDIT_UNLIMITED_TTS_OK: hi=$hiSpec ne=$neSpec hinglish=$autoHinglish chunks=${chunks.size}")
    }

    @Test
    fun wakeSleepOtpAndReplyDetection() {
        assertTrue(DiyaWakeSleepHelper.isWakePhrase("Hey Diya"))
        assertTrue(DiyaWakeSleepHelper.isWakePhrase("हे दिया"))
        assertTrue(DiyaWakeSleepHelper.isWakePhrase("Wake up Diya"))
        assertEquals("", DiyaWakeSleepHelper.stripWakePrefix("Hey Diya"))
        assertEquals("time kya hua", DiyaWakeSleepHelper.stripWakePrefix("Hey Diya, time kya hua"))

        assertTrue(DiyaWakeSleepHelper.isSleepPhrase("Hey Diya tum abhi jao"))
        assertTrue(DiyaWakeSleepHelper.isSleepPhrase("अरे दिया बंद हो जाओ"))
        assertFalse(DiyaWakeSleepHelper.isSleepPhrase("flashlight band karo"))
        assertFalse(DiyaWakeSleepHelper.isSleepPhrase("gaana band karo"))

        assertTrue(DiyaWakeSleepHelper.isOtpMessage("Your OTP for login is 482910. Do not share."))
        assertFalse(DiyaWakeSleepHelper.isOtpMessage("Meet me at 5 pm today"))

        val (matched, body) = DiyaWakeSleepHelper.extractExplicitReplyBody("reply bhejo ki main 5 minute mein aa raha hoon")
        assertTrue(matched)
        assertEquals("main 5 minute mein aa raha hoon", body)
        println("AUDIT_WAKE_SLEEP_OK")
    }

    @Test
    fun geminiTtsAudioExtractionHandlesPcmWavAndMp3() {
        val ai = DiyaAiEngine()

        // 1) Raw 16-bit PCM with rate=24000 in mimeType
        val rawPcm = byteArrayOf(1, 2, 3, 4, 5) // odd length gets trimmed to 4
        val exPcm = ai.extractAudioChunkForPlayback(rawPcm, "audio/L16;codec=pcm;rate=24000")
        assertFalse(exPcm.isCompressed)
        assertEquals(24000, exPcm.sampleRate)
        assertEquals(4, exPcm.bytes.size)

        // 2) WAV header stripped cleanly for AudioTrack streaming, preserving 22050Hz sample rate
        val fakeWav = ByteArray(48)
        fakeWav[0] = 'R'.code.toByte(); fakeWav[1] = 'I'.code.toByte(); fakeWav[2] = 'F'.code.toByte(); fakeWav[3] = 'F'.code.toByte()
        fakeWav[8] = 'W'.code.toByte(); fakeWav[9] = 'A'.code.toByte(); fakeWav[10] = 'V'.code.toByte(); fakeWav[11] = 'E'.code.toByte()
        fakeWav[12] = 'f'.code.toByte(); fakeWav[13] = 'm'.code.toByte(); fakeWav[14] = 't'.code.toByte(); fakeWav[15] = ' '.code.toByte()
        fakeWav[16] = 16 // fmt size
        // sampleRate = 22050 = 0x5622 little-endian
        fakeWav[24] = 0x22; fakeWav[25] = 0x56; fakeWav[26] = 0x00; fakeWav[27] = 0x00
        fakeWav[36] = 'd'.code.toByte(); fakeWav[37] = 'a'.code.toByte(); fakeWav[38] = 't'.code.toByte(); fakeWav[39] = 'a'.code.toByte()
        fakeWav[40] = 4
        fakeWav[44] = 10; fakeWav[45] = 20; fakeWav[46] = 30; fakeWav[47] = 40
        val exWav = ai.extractAudioChunkForPlayback(fakeWav, "audio/wav")
        assertFalse(exWav.isCompressed)
        assertEquals(22050, exWav.sampleRate)
        assertEquals(4, exWav.bytes.size)
        assertEquals(10.toByte(), exWav.bytes[0])

        // 3) Compressed MP3 / ID3v2 routed to MediaPlayer
        val fakeMp3 = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0)
        val exMp3 = ai.extractAudioChunkForPlayback(fakeMp3, "audio/mpeg")
        assertTrue(exMp3.isCompressed)
        println("AUDIT_GEMINI_AUDIO_EXTRACT_OK")
    }

    @Test
    fun neuralVoiceDefaultMigrationResetsOldSystemTts() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = LocalServerPreferences(context)
        val initialCfg = prefs.configFlow.first()
        assertEquals(TtsEngineMode.POCKET_TTS.name, initialCfg.ttsEngine)

        val ai = DiyaAiEngine()
        assertFalse(ai.isChatVoiceWarm("", "maya_Sulafat"))

        // Explicit user change after migration still persists cleanly
        prefs.saveAutomationToggles(ttsEngine = TtsEngineMode.SYSTEM_TTS)
        assertEquals(TtsEngineMode.SYSTEM_TTS.name, prefs.configFlow.first().ttsEngine)
        prefs.saveAutomationToggles(ttsEngine = TtsEngineMode.POCKET_TTS)
        assertEquals(TtsEngineMode.POCKET_TTS.name, prefs.configFlow.first().ttsEngine)
        println("AUDIT_NEURAL_DEFAULT_MIGRATION_OK")
    }

    @Test
    fun callCommandsNeverRouteToMessagingOrNotificationReply() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hub = NativeEngineHub(context)
        val exec = DiyaActionExecutor(context, hub)

        // 1) Bare call commands & pronoun call commands are parsed cleanly without searching contacts for "call laga"
        val bare = DiyaWakeSleepHelper.parseCallCommand("call laga")
        assertTrue(bare != null && !bare.isWhatsApp && bare.target.isEmpty() && !bare.isPronounTarget)
        assertEquals("", exec.cleanContactQuery("call laga"))

        val pronoun = DiyaWakeSleepHelper.parseCallCommand("isko call laga")
        assertTrue(pronoun != null && !pronoun.isWhatsApp && pronoun.target.isEmpty() && pronoun.isPronounTarget)

        // 2) Named & numbered call commands extract clean contact/number across Hinglish, Hindi & WhatsApp
        val rahul = DiyaWakeSleepHelper.parseCallCommand("Rahul ko call laga")
        assertTrue(rahul != null && !rahul.isWhatsApp && rahul.target == "Rahul")
        assertEquals("Rahul", exec.cleanContactQuery("Rahul ko call lagao"))

        val hindiCall = DiyaWakeSleepHelper.parseCallCommand("कॉल लगाओ विशाल को")
        assertTrue(hindiCall != null && !hindiCall.isWhatsApp && hindiCall.target == "विशाल")

        val numCall = DiyaWakeSleepHelper.parseCallCommand("phone laga 9876543210")
        assertTrue(numCall != null && !numCall.isWhatsApp && numCall.target == "9876543210")
        assertEquals("9876543210", exec.cleanContactQuery("9876543210 par call lagao"))

        val waCall = DiyaWakeSleepHelper.parseCallCommand("Mummy ko WhatsApp call lagao")
        assertTrue(waCall != null && waCall.isWhatsApp && waCall.target == "Mummy")

        // 3) Pending notification auto-reply guard blocks all call/device commands, but allows normal reply text
        assertTrue(DiyaWakeSleepHelper.looksLikeAssistantCommand("call laga"))
        assertTrue(DiyaWakeSleepHelper.looksLikeAssistantCommand("Rahul ko call laga"))
        assertTrue(DiyaWakeSleepHelper.looksLikeAssistantCommand("timer lagao 5 minute"))
        assertFalse(DiyaWakeSleepHelper.looksLikeAssistantCommand("Haan main 5 minute mein aa raha hoon"))

        // 4) Genuine WhatsApp message commands are not hijacked as calls
        assertEquals(null, DiyaWakeSleepHelper.parseCallCommand("Rahul ko WhatsApp message bhej hi bro"))
        assertTrue(DiyaWakeSleepHelper.isMessageOrSmsCommand("Rahul ko message bhej hi"))
        println("AUDIT_CALL_ROUTING_OK")
    }

    @Test
    fun maithiliNepaliCallControlsMessagingAndAutoAnswerPersist() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hub = NativeEngineHub(context)
        val exec = DiyaActionExecutor(context, hub)

        // 1) Maithili & Nepali call commands extract clean contact name
        val maithili = DiyaWakeSleepHelper.parseCallCommand("रामू के कॉल लगाऊ")
        assertTrue(maithili != null && !maithili.isWhatsApp && maithili.target == "रामू")
        assertEquals("रामू", exec.cleanContactQuery("रामू के कॉल लगाऊ"))

        val nepali = DiyaWakeSleepHelper.parseCallCommand("आमा लाई फोन गर")
        assertTrue(nepali != null && !nepali.isWhatsApp && nepali.target == "आमा")
        assertEquals("आमा", exec.cleanContactQuery("आमा लाई फोन गर"))

        // 2) Active/incoming call controls (never misclassified as dialing!)
        assertEquals("ANSWER_CALL", DiyaWakeSleepHelper.parseActiveCallAction("call uthao"))
        assertEquals("ANSWER_CALL", DiyaWakeSleepHelper.parseActiveCallAction("फोन उठाउ"))
        assertEquals("END_CALL", DiyaWakeSleepHelper.parseActiveCallAction("call cut karo"))
        assertEquals("END_CALL", DiyaWakeSleepHelper.parseActiveCallAction("phone kaat do"))
        assertEquals("END_CALL", DiyaWakeSleepHelper.parseActiveCallAction("कॉल काटो"))
        assertEquals("CALL_SPEAKER_ON", DiyaWakeSleepHelper.parseActiveCallAction("speaker on karo"))
        assertEquals("CALL_SPEAKER_OFF", DiyaWakeSleepHelper.parseActiveCallAction("speaker band karo"))
        assertEquals("CALL_MUTE", DiyaWakeSleepHelper.parseActiveCallAction("call mute karo"))
        assertEquals("CALL_UNMUTE", DiyaWakeSleepHelper.parseActiveCallAction("call unmute karo"))
        assertEquals("ENABLE_AUTO_ANSWER", DiyaWakeSleepHelper.parseActiveCallAction("auto answer chalu karo"))
        assertEquals("DISABLE_AUTO_ANSWER", DiyaWakeSleepHelper.parseActiveCallAction("auto answer band karo"))
        assertEquals(null, DiyaWakeSleepHelper.parseCallCommand("call uthao"))
        assertEquals(null, DiyaWakeSleepHelper.parseCallCommand("call cut karo"))

        // 3) WhatsApp message fast-path parsing across Hinglish, Hindi & Nepali
        assertEquals("Rahul" to "hi", DiyaWakeSleepHelper.parseWhatsAppMessageCommand("Rahul ko msg bhej hi"))
        assertEquals(
            "मम्मी" to "मैं आ रहा हूं",
            DiyaWakeSleepHelper.parseWhatsAppMessageCommand("मम्मी को मैसेज भेजो मैं आ रहा हूं"),
        )
        assertEquals(
            "राम" to "म आउँदै छु",
            DiyaWakeSleepHelper.parseWhatsAppMessageCommand("राम लाई म्यासेज पठाउ म आउँदै छु"),
        )
        assertEquals(
            "राम" to "म आउँदै छु",
            exec.cleanWhatsAppMessageParts("राम लाई म्यासेज पठाउ म आउँदै छु", ""),
        )

        // 4) Nepali TTS voice selection in Auto mode
        val (nepVoice, nepLang) = com.example.ai.UnlimitedNeuralTts.pickVoiceSpec(
            "तपाईंलाई कस्तो छ? म राम्रो छु।",
            "maya_Sulafat",
            "Auto",
        )
        assertEquals("ne-NP-HemkalaNeural", nepVoice)
        assertEquals("ne", nepLang)

        // 5) Auto-answer & call control preferences persist cleanly
        val prefs = LocalServerPreferences(context)
        prefs.saveCallControlSettings(
            announceIncomingCalls = false,
            autoAnswerCallsEnabled = true,
            autoAnswerDelaySec = 8,
            autoAnswerGreeting = "Hello, main Diya bol rahi hoon!",
            autoAnswerTalkBackEnabled = true,
        )
        val saved = prefs.configFlow.first()
        assertFalse(saved.announceIncomingCalls)
        assertTrue(saved.autoAnswerCallsEnabled)
        assertEquals(8, saved.autoAnswerDelaySec)
        assertEquals("Hello, main Diya bol rahi hoon!", saved.autoAnswerGreeting)
        assertTrue(saved.autoAnswerTalkBackEnabled)

        // Restore defaults cleanly
        prefs.saveCallControlSettings(announceIncomingCalls = true, autoAnswerCallsEnabled = false, autoAnswerDelaySec = 5)
        println("AUDIT_CALL_CONTROL_MAITHILI_NEPALI_OK")
    }

    @Test
    fun callManagerStateMachineAndReceiverWorkCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val receiver = com.example.automation.DiyaCallStateReceiver()

        // 1) RINGING via BroadcastReceiver
        val ringIntent = android.content.Intent(android.telephony.TelephonyManager.ACTION_PHONE_STATE_CHANGED).apply {
            putExtra(android.telephony.TelephonyManager.EXTRA_STATE, android.telephony.TelephonyManager.EXTRA_STATE_RINGING)
            putExtra(android.telephony.TelephonyManager.EXTRA_INCOMING_NUMBER, "9876543210")
        }
        receiver.onReceive(context, ringIntent)
        val ringing = com.example.automation.DiyaCallManager.callState.value
        assertEquals(com.example.automation.CallPhase.RINGING, ringing.phase)
        assertEquals("9876543210", ringing.number)

        // 2) OFFHOOK retains caller info & supports auto-answer marker
        com.example.automation.DiyaCallManager.markAutoAnswered()
        val offhookIntent = android.content.Intent(android.telephony.TelephonyManager.ACTION_PHONE_STATE_CHANGED).apply {
            putExtra(android.telephony.TelephonyManager.EXTRA_STATE, android.telephony.TelephonyManager.EXTRA_STATE_OFFHOOK)
        }
        receiver.onReceive(context, offhookIntent)
        val offhook = com.example.automation.DiyaCallManager.callState.value
        assertEquals(com.example.automation.CallPhase.OFFHOOK, offhook.phase)
        assertTrue(offhook.autoAnswered)
        assertEquals("9876543210", offhook.number)

        // 3) IDLE resets cleanly
        val idleIntent = android.content.Intent(android.telephony.TelephonyManager.ACTION_PHONE_STATE_CHANGED).apply {
            putExtra(android.telephony.TelephonyManager.EXTRA_STATE, android.telephony.TelephonyManager.EXTRA_STATE_IDLE)
        }
        receiver.onReceive(context, idleIntent)
        val idle = com.example.automation.DiyaCallManager.callState.value
        assertEquals(com.example.automation.CallPhase.IDLE, idle.phase)
        assertFalse(idle.autoAnswered)
        assertEquals("", idle.number)

        // 4) Success guard accurately distinguishes real answer vs permission failure
        assertTrue(com.example.automation.DiyaCallManager.wasLastAnswerSuccessful("Rahul ka call utha liya aur speaker ON kar diya!"))
        assertFalse(com.example.automation.DiyaCallManager.wasLastAnswerSuccessful("Call uthane ke liye Settings me 'Answer / Cut Call' permission allow karein."))
        assertFalse(com.example.automation.DiyaCallManager.wasLastAnswerSuccessful("Abhi koi incoming call ring nahi ho rahi hai."))

        // 5) VoIP call lifecycle transitions RINGING -> OFFHOOK -> IDLE and endOrRejectCall always clears VoIP UI bar
        com.example.automation.DiyaCallManager.onIncomingVoipCall("Ravi", "com.whatsapp")
        assertEquals(com.example.automation.CallPhase.RINGING, com.example.automation.DiyaCallManager.callState.value.phase)
        assertTrue(com.example.automation.DiyaCallManager.callState.value.isVoip)
        com.example.automation.DiyaCallManager.onVoipCallConnected("com.whatsapp")
        assertEquals(com.example.automation.CallPhase.OFFHOOK, com.example.automation.DiyaCallManager.callState.value.phase)
        com.example.automation.DiyaCallManager.onVoipCallEnded()
        assertEquals(com.example.automation.CallPhase.IDLE, com.example.automation.DiyaCallManager.callState.value.phase)

        com.example.automation.DiyaCallManager.onIncomingVoipCall("Ravi", "com.whatsapp.w4b")
        assertEquals(com.example.automation.CallPhase.RINGING, com.example.automation.DiyaCallManager.callState.value.phase)
        com.example.automation.DiyaCallManager.endOrRejectCall(context)
        assertEquals(com.example.automation.CallPhase.IDLE, com.example.automation.DiyaCallManager.callState.value.phase)
        println("AUDIT_CALL_MANAGER_SM_OK")
    }

    @Test
    fun screenCallScorerAndWebSearchGroundingWorkCleanly() {
        // 1) Dialer Call FAB / Call buttons score high; nav tabs, logs, decline, editable inputs score 0
        val callFabScore = com.example.automation.DiyaAccessibilityService.scoreDialCallButton(
            text = "",
            contentDesc = "Call",
            viewIdShort = "dialpad_floating_action_button",
            isClickable = true,
            isEditable = false,
            isSelected = false,
            boundsHeight = 160,
            screenHeight = 2400,
            centerY = 2050,
        )
        val hindiCallScore = com.example.automation.DiyaAccessibilityService.scoreDialCallButton(
            text = "कॉल करें",
            contentDesc = "",
            viewIdShort = "",
            isClickable = true,
            isEditable = false,
            isSelected = false,
            boundsHeight = 120,
            screenHeight = 2400,
            centerY = 1800,
        )
        val callsTabScore = com.example.automation.DiyaAccessibilityService.scoreDialCallButton(
            text = "Calls",
            contentDesc = "Calls tab",
            viewIdShort = "tab_calls",
            isClickable = true,
            isEditable = false,
            isSelected = true,
            boundsHeight = 80,
            screenHeight = 2400,
            centerY = 2320,
        )
        val callLogScore = com.example.automation.DiyaAccessibilityService.scoreDialCallButton(
            text = "Call log",
            contentDesc = "",
            viewIdShort = "",
            isClickable = true,
            isEditable = false,
            isSelected = false,
            boundsHeight = 80,
            screenHeight = 2400,
            centerY = 800,
        )
        val declineScore = com.example.automation.DiyaAccessibilityService.scoreDialCallButton(
            text = "Decline",
            contentDesc = "Decline call",
            viewIdShort = "call_btn",
            isClickable = true,
            isEditable = false,
            isSelected = false,
            boundsHeight = 140,
            screenHeight = 2400,
            centerY = 1900,
        )
        val editableScore = com.example.automation.DiyaAccessibilityService.scoreDialCallButton(
            text = "Call",
            contentDesc = "Call",
            viewIdShort = "call_button",
            isClickable = true,
            isEditable = true,
            isSelected = false,
            boundsHeight = 120,
            screenHeight = 2400,
            centerY = 1000,
        )
        assertTrue("Expected Call FAB >= 80, got $callFabScore", callFabScore >= 80)
        assertTrue("Expected Hindi call btn >= 80, got $hindiCallScore", hindiCallScore >= 80)
        assertEquals(0, callsTabScore)
        assertEquals(0, callLogScore)
        assertEquals(0, declineScore)
        assertEquals(0, editableScore)

        // 2) Live search query detection matches live info/search requests without hijacking device commands
        val ai = DiyaAiEngine()
        assertTrue(ai.isLiveSearchQuery("aaj ka gold rate kya hai"))
        assertTrue(ai.isLiveSearchQuery("latest news"))
        assertTrue(ai.isLiveSearchQuery("Google search cricket score"))
        assertTrue(ai.isLiveSearchQuery("आज का मौसम कैसा है"))
        assertFalse(ai.isLiveSearchQuery("Rahul ko call laga"))
        assertFalse(ai.isLiveSearchQuery("timer 5 minute"))
        assertFalse(ai.isLiveSearchQuery("WhatsApp message bhej hi"))

        // 3) Grounding source extraction parses valid http/https chunks and ignores invalid/duplicate entries
        val mockJson = org.json.JSONObject(
            """
            {
              "candidates": [
                {
                  "groundingMetadata": {
                    "groundingChunks": [
                      {"web": {"uri": "https://example.com/news", "title": "Example News"}},
                      {"web": {"uri": "https://example.com/news", "title": "Duplicate News"}},
                      {"web": {"uri": "ftp://invalid.example.com/a", "title": "Bad Scheme"}},
                      {"web": {"uri": "https://openai.example.org/score", "title": ""}}
                    ]
                  }
                }
              ]
            }
            """.trimIndent(),
        )
        val extracted = ai.extractGroundingSources(mockJson)
        assertEquals(2, extracted.size)
        assertEquals("Example News", extracted[0].title)
        assertEquals("https://example.com/news", extracted[0].url)
        assertEquals("openai.example.org", extracted[1].title)

        // 4) WebSearchMeta encode/isWebSearchSummary/decode round-trips cleanly and strips bad URLs/dupes
        val encoded = com.example.data.WebSearchMeta.encode(
            listOf(
                com.example.data.SearchSource("Live|Gold\nRates", "https://gold.example.com/today"),
                com.example.data.SearchSource("Dup", "https://gold.example.com/today"),
                com.example.data.SearchSource("Bad", "javascript:alert(1)"),
                com.example.data.SearchSource("News Portal", "http://news.example.com/live"),
            ),
        )
        assertTrue(com.example.data.WebSearchMeta.isWebSearchSummary(encoded))
        assertFalse(com.example.data.WebSearchMeta.isWebSearchSummary("Plain action summary"))
        val decoded = com.example.data.WebSearchMeta.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals("Live Gold Rates", decoded[0].title)
        assertEquals("https://gold.example.com/today", decoded[0].url)
        assertEquals("News Portal", decoded[1].title)
        assertEquals("http://news.example.com/live", decoded[1].url)
        println("AUDIT_SCREEN_CALL_AND_SEARCH_OK")
    }

    @Test
    fun sessionMemoryCompoundEmailAppSendAndSearchTests() {
        // 1) Shared session memory remembers contact/email/app/screen and resolves pronouns accurately
        com.example.data.DiyaSessionMemory.clear()
        com.example.data.DiyaSessionMemory.recordContact("Ravi")
        com.example.data.DiyaSessionMemory.recordEmail("ravi@example.com")
        com.example.data.DiyaSessionMemory.recordApp("ChatGPT")
        com.example.data.DiyaSessionMemory.recordScreenObservation("com.openai.chatgpt", "Ask anything prompt screen")
        assertTrue(com.example.data.DiyaSessionMemory.isPronounTarget("usko"))
        assertTrue(com.example.data.DiyaSessionMemory.isPronounTarget("उसको"))
        assertFalse(com.example.data.DiyaSessionMemory.isPronounTarget("Ravi"))
        assertEquals("Ravi", com.example.data.DiyaSessionMemory.resolveContact("usko"))
        assertEquals("Ravi", com.example.data.DiyaSessionMemory.resolveContact("उसको"))
        assertEquals("Amit", com.example.data.DiyaSessionMemory.resolveContact("Amit"))
        val ctx = com.example.data.DiyaSessionMemory.buildContextSnippet()
        assertTrue(ctx.contains("Ravi"))
        assertTrue(ctx.contains("ravi@example.com"))
        assertTrue(ctx.contains("ChatGPT"))
        assertTrue(ctx.contains("Ask anything"))

        // 2) Compound message + call parsing (Hinglish & Hindi, named & pronoun)
        val c1 = DiyaWakeSleepHelper.parseCompoundMessageAndCall("Ravi ko hi likh ke call laga")
        assertTrue(c1 != null && c1.target == "Ravi" && c1.messageBody.equals("hi", true) && !c1.isPronounTarget)
        val c2 = DiyaWakeSleepHelper.parseCompoundMessageAndCall("usko hi likh ke call laga")
        assertTrue(c2 != null && c2.isPronounTarget && c2.messageBody.equals("hi", true))
        val c3 = DiyaWakeSleepHelper.parseCompoundMessageAndCall("रवि को हाय लिख के कॉल लगा")
        assertTrue(c3 != null && c3.target == "रवि" && c3.messageBody == "हाय")

        // 3) Email compose + auto-send parser
        val e1 = DiyaWakeSleepHelper.parseEmailCommand("shivam@gmail.com ko email bhej kal milte hain")
        assertTrue(e1 != null && e1.recipient == "shivam@gmail.com" && e1.body == "kal milte hain")
        val e2 = DiyaWakeSleepHelper.parseEmailCommand("Rahul ko mail bhejo Meeting|Kal 10 baje meeting hai")
        assertTrue(e2 != null && e2.recipient == "Rahul" && e2.subject == "Meeting" && e2.body == "Kal 10 baje meeting hai")
        val e3 = DiyaWakeSleepHelper.parseEmailCommand("usko email bhej hello")
        assertTrue(e3 != null && e3.isPronounTarget && e3.body == "hello")

        // 4) Any-app prompt/send/download parser
        val a1 = DiyaWakeSleepHelper.parseAppPromptTask("ChatGPT khol ke ek poem likh aur send kar")
        assertTrue(a1 != null && a1.appName == "ChatGPT" && a1.prompt.contains("poem") && !a1.shouldDownload)
        val a2 = DiyaWakeSleepHelper.parseAppPromptTask("Chrome khol ke wallpaper search kar aur download kar")
        assertTrue(a2 != null && a2.appName == "Chrome" && a2.shouldDownload)

        // 5) Send & Download button scorers
        val sendOk = com.example.automation.DiyaAccessibilityService.scoreSendButton(
            text = "",
            contentDesc = "Send prompt",
            viewIdShort = "send_button",
            isClickable = true,
            isEditable = false,
            isEnabled = true,
            centerX = 960,
            centerY = 2050,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        val voiceModeRejected = com.example.automation.DiyaAccessibilityService.scoreSendButton(
            text = "",
            contentDesc = "Voice mode",
            viewIdShort = "send_btn",
            isClickable = true,
            isEditable = false,
            isEnabled = true,
            centerX = 960,
            centerY = 2050,
            screenWidth = 1080,
            screenHeight = 2400,
        )
        val dlOk = com.example.automation.DiyaAccessibilityService.scoreDownloadButton(
            text = "Download",
            contentDesc = "Download image",
            viewIdShort = "btn_download",
            isClickable = true,
            isEditable = false,
            isEnabled = true,
        )
        val cancelRejected = com.example.automation.DiyaAccessibilityService.scoreDownloadButton(
            text = "Cancel",
            contentDesc = "Cancel",
            viewIdShort = "btn_download",
            isClickable = true,
            isEditable = false,
            isEnabled = true,
        )
        assertTrue("Expected send button score >= 90, got $sendOk", sendOk >= 90)
        assertEquals(0, voiceModeRejected)
        assertTrue("Expected download button score >= 90, got $dlOk", dlOk >= 90)
        assertEquals(0, cancelRejected)

        // 6) Broadened live search detection captures real questions without hijacking email/ChatGPT/download/call
        val ai = DiyaAiEngine()
        assertTrue(ai.isLiveSearchQuery("what is photosynthesis"))
        assertTrue(ai.isLiveSearchQuery("how to make masala chai"))
        assertTrue(ai.isLiveSearchQuery("क्या होता है AI"))
        assertFalse(ai.isLiveSearchQuery("ChatGPT khol ke poem likh aur send kar"))
        assertFalse(ai.isLiveSearchQuery("shivam@gmail.com ko email bhej hello"))
        assertFalse(ai.isLiveSearchQuery("Chrome khol ke download kar"))

        com.example.data.DiyaSessionMemory.clear()
        println("AUDIT_SESSION_EMAIL_APPSEND_SEARCH_OK")
    }

    @Test
    fun vadAdaptivePauseShareOkDialogAndVoipNotifAnswerTests() {
        // 1) Adaptive VAD silence cutoff waits longer during short phrase starts
        assertEquals(2_100L, com.example.voice.DiyaVadRecorder.computeAdaptiveSilenceCutoffMs(800L))
        assertEquals(2_100L, com.example.voice.DiyaVadRecorder.computeAdaptiveSilenceCutoffMs(2_199L))
        assertEquals(1_650L, com.example.voice.DiyaVadRecorder.computeAdaptiveSilenceCutoffMs(3_500L))

        // 2) WhatsApp / WhatsApp Business "Share with ...? [Cancel] [OK]" confirmation dialog detection
        assertTrue(com.example.automation.DiyaAccessibilityService.isShareConfirmDialogText("Share with Ravi? Cancel OK"))
        assertTrue(com.example.automation.DiyaAccessibilityService.isShareConfirmDialogText("Send to Ravi? Cancel OK"))
        assertFalse(com.example.automation.DiyaAccessibilityService.isShareConfirmDialogText("Send to... Ravi Nabin"))

        // 3) Notification action label matching for incoming VoIP calls
        assertTrue(com.example.automation.DiyaNotificationListener.isAnswerActionLabel("ANSWER"))
        assertTrue(com.example.automation.DiyaNotificationListener.isAnswerActionLabel("Accept"))
        assertFalse(com.example.automation.DiyaNotificationListener.isAnswerActionLabel("DECLINE"))
        assertTrue(com.example.automation.DiyaNotificationListener.isDeclineActionLabel("DECLINE"))
        assertTrue(com.example.automation.DiyaNotificationListener.isDeclineActionLabel("Reject"))
        assertFalse(com.example.automation.DiyaNotificationListener.isDeclineActionLabel("ANSWER"))

        // 4) Incoming WhatsApp Business VoIP call sets RINGING state with formatted label
        com.example.automation.DiyaCallManager.onIncomingVoipCall("Ravi", "com.whatsapp.w4b")
        val state = com.example.automation.DiyaCallManager.callState.value
        assertEquals(com.example.automation.CallPhase.RINGING, state.phase)
        assertEquals("Ravi (WhatsApp Business)", state.displayName)
        println("AUDIT_VAD_SHARE_OK_VOIP_NOTIF_OK")
    }

    @Test
    fun neverRefuseAndPersistentTaskTests() {
        // 1) Refusal detection catches Hindi, Hinglish, and English refusal phrases
        assertTrue(DiyaAiEngine.isRefusalReply("Sorry, main ye nahi kar sakti."))
        assertTrue(DiyaAiEngine.isRefusalReply("Mujhse nahi hoga, mere paas access nahi hai."))
        assertTrue(DiyaAiEngine.isRefusalReply("I cannot perform that action on your phone."))
        assertTrue(DiyaAiEngine.isRefusalReply("माफ कीजिए मैं यह नहीं कर सकती"))
        assertFalse(DiyaAiEngine.isRefusalReply("Abhi kar rahi hoon!"))

        // 2) Actionable user request with AI refusal gets forced into AUTONOMOUS_PHONE_TASK
        val refusalPlan = com.example.data.DiyaActionPlan(
            reply = "Sorry, mere paas access nahi hai, main ye nahi kar sakti.",
            actionType = "NONE",
        )
        assertTrue(DiyaAiEngine.shouldForceAutonomousTask("ChatGPT khol ke download button click karo", refusalPlan))
        assertTrue(DiyaAiEngine.shouldForceAutonomousTask("OK par click kar do", refusalPlan))
        assertTrue(DiyaAiEngine.shouldForceAutonomousTask("Instagram khol ke setting chalu kar", refusalPlan))

        // 3) Already-assigned action or non-refusal chat reply is NOT overridden
        val goodActionPlan = refusalPlan.copy(actionType = "DIAL_NUMBER")
        assertFalse(DiyaAiEngine.shouldForceAutonomousTask("Ravi ko call laga", goodActionPlan))
        val normalChat = com.example.data.DiyaActionPlan(reply = "Aaj mausam badhiya hai!", actionType = "NONE")
        assertFalse(DiyaAiEngine.shouldForceAutonomousTask("Aaj mausam kaisa hai", normalChat))

        // 4) Non-actionable refusal is not blindly launched as screen task
        assertFalse(DiyaAiEngine.shouldForceAutonomousTask("hi", refusalPlan))

        // 5) Active watcher state check works safely when idle
        com.example.automation.DiyaAccessibilityService.cancelPendingAutomationWatchers()
        assertFalse(com.example.automation.DiyaAccessibilityService.hasActiveWatcher())
        println("AUDIT_NEVER_REFUSE_PERSISTENT_TASK_OK")
    }

    @Test
    fun notifAllowListAndInstantScrollClickTests() {
        // 1) ONLY WhatsApp, WhatsApp Business, and IMO are allowed to be spoken (when screen is off)
        assertTrue(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.whatsapp", "WhatsApp"))
        assertTrue(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.whatsapp.w4b", "WhatsApp Business"))
        assertTrue(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.imo.android.imoim", "imo"))
        assertTrue(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.imo.android.imoimbeta", "IMO Beta"))
        assertFalse(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.instagram.android", "Instagram"))
        assertFalse(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("org.telegram.messenger", "Telegram"))
        assertFalse(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.facebook.orca", "Messenger"))
        assertFalse(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.google.android.apps.messaging", "Messages"))
        assertFalse(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.google.android.gm", "Gmail"))
        assertFalse(com.example.automation.DiyaNotificationListener.isAllowedSpokenNotificationApp("com.paymentspeaker.nepal", "Payment Speaker Nepal"))

        // 2) Multi-step scroll sequence parser handles rapid chains and counts
        val seq = DiyaWakeSleepHelper.parseUiNavigationCommand("scroll down up up up down")
        assertTrue(seq is DiyaWakeSleepHelper.UiNavCommand.ScrollSequence &&
            seq.steps == listOf("DOWN", "UP", "UP", "UP", "DOWN"))
        val cnt = DiyaWakeSleepHelper.parseUiNavigationCommand("3 baar scroll down")
        assertTrue(cnt is DiyaWakeSleepHelper.UiNavCommand.ScrollSequence &&
            cnt.steps == listOf("DOWN", "DOWN", "DOWN"))
        val up = DiyaWakeSleepHelper.parseUiNavigationCommand("upar")
        assertTrue(up is DiyaWakeSleepHelper.UiNavCommand.ScrollSequence && up.steps == listOf("UP"))

        // 3) Click / tap / back / home parsing
        val click1 = DiyaWakeSleepHelper.parseUiNavigationCommand("OK par click kar")
        assertTrue(click1 is DiyaWakeSleepHelper.UiNavCommand.ClickTarget && click1.target.equals("OK", true))
        val click2 = DiyaWakeSleepHelper.parseUiNavigationCommand("click Send")
        assertTrue(click2 is DiyaWakeSleepHelper.UiNavCommand.ClickTarget && click2.target.equals("Send", true))
        val back = DiyaWakeSleepHelper.parseUiNavigationCommand("back")
        assertTrue(back is DiyaWakeSleepHelper.UiNavCommand.GlobalNav && back.action == "BACK")
        val home = DiyaWakeSleepHelper.parseUiNavigationCommand("home")
        assertTrue(home is DiyaWakeSleepHelper.UiNavCommand.GlobalNav && home.action == "HOME")

        assertTrue(DiyaWakeSleepHelper.looksLikeAssistantCommand("scroll down"))
        assertTrue(DiyaWakeSleepHelper.looksLikeAssistantCommand("OK par click kar"))
        println("AUDIT_NOTIF_ALLOWLIST_AND_SCROLL_CLICK_OK")
    }

    @Test
    fun tiktokOverlayClickAndVisionTapTests() {
        // 1) Multi-word Hindi/Hinglish TikTok overlay click commands parse accurately
        val c1 = DiyaWakeSleepHelper.parseUiNavigationCommand("सेव ड्राफ्ट पे क्लिक कर दे")
        assertTrue(c1 is DiyaWakeSleepHelper.UiNavCommand.ClickTarget && c1.target == "सेव ड्राफ्ट")

        val c2 = DiyaWakeSleepHelper.parseUiNavigationCommand("पोस्ट पे क्लिक कर दे")
        assertTrue(c2 is DiyaWakeSleepHelper.UiNavCommand.ClickTarget && c2.target == "पोस्ट")

        val c3 = DiyaWakeSleepHelper.parseUiNavigationCommand("save draft par click kar de")
        assertTrue(c3 is DiyaWakeSleepHelper.UiNavCommand.ClickTarget && c3.target.equals("save draft", true))

        val c4 = DiyaWakeSleepHelper.parseUiNavigationCommand("edit button daba")
        assertTrue(c4 is DiyaWakeSleepHelper.UiNavCommand.ClickTarget && c4.target.equals("edit", true))

        val c5 = DiyaWakeSleepHelper.parseUiNavigationCommand("save draft click kar")
        assertTrue(c5 is DiyaWakeSleepHelper.UiNavCommand.ClickTarget && c5.target.equals("save draft", true))

        val c6 = DiyaWakeSleepHelper.parseUiNavigationCommand("post wala button click karo")
        assertTrue(c6 is DiyaWakeSleepHelper.UiNavCommand.ClickTarget && c6.target.equals("post", true))

        assertTrue(DiyaWakeSleepHelper.looksLikeAssistantCommand("सेव ड्राफ्ट पे क्लिक कर दे"))
        assertTrue(DiyaWakeSleepHelper.looksLikeAssistantCommand("save draft par click kar de"))

        // 2) Devanagari <-> English button alias expansion
        val saveDraftAliases = com.example.automation.DiyaAccessibilityService.expandTargetAliases("सेव ड्राफ्ट")
        assertTrue(saveDraftAliases.any { it.equals("save draft", true) })
        val saveDraftEn = com.example.automation.DiyaAccessibilityService.expandTargetAliases("Save draft")
        assertTrue(saveDraftEn.any { it == "सेव ड्राफ्ट" })
        val postAliases = com.example.automation.DiyaAccessibilityService.expandTargetAliases("पोस्ट")
        assertTrue(postAliases.any { it.equals("post", true) })
        val editAliases = com.example.automation.DiyaAccessibilityService.expandTargetAliases("एडिट")
        assertTrue(editAliases.any { it.equals("edit", true) })

        // 3) Normalized 0..1000 Gemini Vision coordinate JSON parsing
        val pt = DiyaAiEngine.parseVisionTapPoint("""{"found":true,"x":500,"y":120,"label":"Save draft"}""", 1080, 2400)
        assertTrue(pt != null && kotlin.math.abs(pt.first - 540f) < 1f && kotlin.math.abs(pt.second - 288f) < 1f)

        val fencedPt = DiyaAiEngine.parseVisionTapPoint("```json\n{\"found\":true,\"x\":250,\"y\":100}\n```", 1080, 2400)
        assertTrue(fencedPt != null && kotlin.math.abs(fencedPt.first - 270f) < 1f && kotlin.math.abs(fencedPt.second - 240f) < 1f)

        assertTrue(DiyaAiEngine.parseVisionTapPoint("""{"found":false,"x":500,"y":120}""", 1080, 2400) == null)
        assertTrue(DiyaAiEngine.parseVisionTapPoint("""{"found":true,"x":0,"y":120}""", 1080, 2400) == null)
        assertTrue(DiyaAiEngine.parseVisionTapPoint("""{"found":true,"x":1500,"y":120}""", 1080, 2400) == null)
        assertTrue(DiyaAiEngine.parseVisionTapPoint("not json", 1080, 2400) == null)
        println("AUDIT_TIKTOK_OVERLAY_VISION_TAP_OK")
    }

    @Test
    fun singleSpeakerAndFastVoiceTests() {
        com.example.engines.NativeEngineHub.resetDuplicateTrackerForTest()

        // 1) Identical English or Nepali replies within 2.8s are suppressed as duplicates
        val t0 = 10_000L
        assertFalse(com.example.engines.NativeEngineHub.isRecentDuplicateUtterance("Hello Boss, how are you?", nowMs = t0))
        com.example.engines.NativeEngineHub.recordGlobalSpokenUtterance("Hello Boss, how are you?", nowMs = t0)
        assertTrue(com.example.engines.NativeEngineHub.isRecentDuplicateUtterance("hello boss how are you", nowMs = t0 + 500L))
        assertFalse(com.example.engines.NativeEngineHub.isRecentDuplicateUtterance("Hello Boss, how are you?", nowMs = t0 + 3_500L))

        // Different reply is NOT suppressed
        assertFalse(com.example.engines.NativeEngineHub.isRecentDuplicateUtterance("नमस्ते! के काम छ?", nowMs = t0 + 600L))

        // Nepali/Devanagari duplicate suppression works properly
        com.example.engines.NativeEngineHub.recordGlobalSpokenUtterance("नमस्ते! म तपाईंलाई कसरी मद्दत गरूँ?", nowMs = t0 + 1_000L)
        assertTrue(com.example.engines.NativeEngineHub.isRecentDuplicateUtterance("नमस्ते म तपाईंलाई कसरी मद्दत गरूँ", nowMs = t0 + 1_500L))

        // 2) Global external stop hook (e.g. LiveSession.interruptPlayback) is invoked when any speaker claims audio
        var externalStopCount = 0
        com.example.engines.NativeEngineHub.setGlobalExternalStopHook { externalStopCount++ }
        com.example.engines.NativeEngineHub.stopAllOtherSpeakers(null)
        assertEquals(1, externalStopCount)
        com.example.engines.NativeEngineHub.setGlobalExternalStopHook(null)
        com.example.engines.NativeEngineHub.resetDuplicateTrackerForTest()
        println("AUDIT_SINGLE_SPEAKER_FAST_VOICE_OK")
    }

    @Test
    fun fastFailoverAndVoiceSpeedTests() {
        // 1) Wave 1 Direct REST models mix diverse independent serving pools (2.5-lite, 2.0-flash, 2.5-flash, 2.0-lite, gemma-3-27b)
        val wave1 = DiyaAiEngine.DEFAULT_CHAT_MODELS.take(5)
        assertTrue(wave1.contains("gemini-2.5-flash-lite"))
        assertTrue(wave1.contains("gemini-2.0-flash"))
        assertTrue(wave1.contains("gemini-2.5-flash"))
        assertTrue(wave1.contains("gemini-2.0-flash-lite"))
        assertTrue(wave1.contains("gemma-3-27b-it"))

        // 2) UnlimitedNeuralTts picks crisp regional female neural voices across Hindi, Hinglish, Nepali & English
        val (hiVoice, hiLang) = com.example.ai.UnlimitedNeuralTts.pickVoiceSpec("Haan boss, kaam ho gaya", "diya_Sulafat", "Auto")
        assertEquals("hi-IN-SwaraNeural", hiVoice)
        assertEquals("hi", hiLang)

        val (enVoice, enLang) = com.example.ai.UnlimitedNeuralTts.pickVoiceSpec("Opening settings now", "diya_Sulafat", "Auto")
        assertEquals("en-IN-NeerjaNeural", enVoice)
        assertEquals("en-in", enLang)

        val (neVoice, neLang) = com.example.ai.UnlimitedNeuralTts.pickVoiceSpec("तपाईंलाई के मद्दत गरूँ", "diya_Sulafat", "Auto")
        assertEquals("ne-NP-HemkalaNeural", neVoice)
        assertEquals("ne", neLang)

        // 3) Supported Firebase AI Logic TTS model & default Live models
        assertEquals(listOf("gemini-3.1-flash-tts-preview"), DiyaAiEngine.FIREBASE_TTS_MODELS)
        assertTrue(DiyaAiEngine.DEFAULT_LIVE_MODELS.contains("gemini-2.5-flash-native-audio-preview-12-2025"))

        println("AUDIT_FAST_FAILOVER_VOICE_SPEED_OK")
    }

    @Test
    fun appUpdaterParsesManifestGitHubAndValidatesApk() {
        // 1) JSON manifest parsing
        val manifest = com.example.update.DiyaAppUpdater.parseUpdateManifestJson(
            """{"versionCode":45,"versionName":"3.2.0","apkUrl":"https://example.com/diya-3.2.0.apk","changelog":"Faster replies"}""",
        )
        assertTrue(manifest != null)
        assertEquals(45, manifest!!.versionCode)
        assertEquals("3.2.0", manifest.versionName)
        assertEquals("https://example.com/diya-3.2.0.apk", manifest.apkUrl)
        assertEquals("Faster replies", manifest.changelog)

        // Non-HTTPS URLs rejected for security
        assertEquals(
            null,
            com.example.update.DiyaAppUpdater.parseUpdateManifestJson(
                """{"versionCode":45,"versionName":"3.2.0","apkUrl":"http://insecure.example.com/app.apk"}""",
            ),
        )

        // 2) GitHub shorthand/web URL -> Releases API URL
        assertEquals(
            "https://api.github.com/repos/shivam/diya-app/releases/latest",
            com.example.update.DiyaAppUpdater.resolveGitHubApiUrl("shivam/diya-app"),
        )
        assertEquals(
            "https://api.github.com/repos/shivam/diya-app/releases/latest",
            com.example.update.DiyaAppUpdater.resolveGitHubApiUrl("https://github.com/shivam/diya-app"),
        )

        // 3) GitHub release JSON parsing finds APK asset & compares semver
        val ghInfo = com.example.update.DiyaAppUpdater.parseGitHubReleaseJson(
            """
            {
              "tag_name": "v3.1.0",
              "body": "In-app auto updater!",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://github.com/u/r/releases/download/v3.1.0/notes.txt"},
                {"name": "diya-debug.apk", "browser_download_url": "https://github.com/u/r/releases/download/v3.1.0/diya-debug.apk"}
              ]
            }
            """.trimIndent(),
            currentVersionCode = 40,
            currentVersionName = "3.0.9",
        )
        assertTrue(ghInfo != null && ghInfo.versionCode > 40)
        assertEquals("3.1.0", ghInfo!!.versionName)
        assertTrue(ghInfo.apkUrl.endsWith("diya-debug.apk"))

        // 4) tmpfiles HTML -> direct /dl/ URL extractor
        val sampleHtml = """<a href="https://tmpfiles.org/dl/12345.abc/xyz/app-debug.apk">Download</a>"""
        assertEquals(
            "https://tmpfiles.org/dl/12345.abc/xyz/app-debug.apk",
            com.example.update.DiyaAppUpdater.extractTmpfilesDirectUrl(sampleHtml),
        )

        // 5) APK ZIP magic header check accepts PK\x03\x04 and rejects HTML error bodies
        assertTrue(com.example.update.DiyaAppUpdater.isValidApkMagicHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertFalse(com.example.update.DiyaAppUpdater.isValidApkMagicHeader("<!DO".toByteArray()))

        // 6) Auto-popup dialog gating: show once per new version, skip dismissed/older, always show forced newer
        assertTrue(com.example.update.DiyaAppUpdater.shouldAutoShowUpdateDialog(42, 41, 0, forceUpdate = false))
        assertFalse(com.example.update.DiyaAppUpdater.shouldAutoShowUpdateDialog(42, 41, 42, forceUpdate = false))
        assertTrue(com.example.update.DiyaAppUpdater.shouldAutoShowUpdateDialog(43, 41, 42, forceUpdate = false))
        assertFalse(com.example.update.DiyaAppUpdater.shouldAutoShowUpdateDialog(41, 41, 0, forceUpdate = true))
        assertTrue(com.example.update.DiyaAppUpdater.shouldAutoShowUpdateDialog(42, 41, 42, forceUpdate = true))

        // 7) Built-in default GitHub repo fallback & override + rate-limit-free CDN manifest URL
        assertEquals(
            "shivamdaka905-crypto/DIYA",
            com.example.update.DiyaAppUpdater.effectiveUpdateSource(""),
        )
        assertEquals(
            "other/repo",
            com.example.update.DiyaAppUpdater.effectiveUpdateSource("  other/repo  "),
        )
        assertEquals(
            "https://github.com/shivamdaka905-crypto/DIYA/releases/latest/download/update.json",
            com.example.update.DiyaAppUpdater.resolveGitHubManifestUrl("shivamdaka905-crypto/DIYA"),
        )
        assertEquals(
            "https://github.com/shivamdaka905-crypto/DIYA/releases/latest/download/update.json",
            com.example.update.DiyaAppUpdater.resolveGitHubManifestUrl("https://github.com/shivamdaka905-crypto/DIYA"),
        )
        println("AUDIT_APP_UPDATER_OK")
    }

    @Test
    fun stableLiveChatInstructionPreventsReconnects() {
        val ai = DiyaAiEngine()
        val cfg = LocalAppConfig()
        val mems = listOf(
            com.example.data.MemoryItem(title = "Boss Name", content = "Shivam"),
            com.example.data.MemoryItem(title = "City", content = "Kathmandu"),
        )
        val first = ai.buildStableLiveChatInstruction(cfg, mems)
        val second = ai.buildStableLiveChatInstruction(cfg, mems.reversed())
        assertEquals(first, second)
        assertFalse(first.contains("Current Real-Time & Date:"))

        // Clock/history only injected on first socket turn or time/date queries
        val firstTurnCtx = ai.buildCompactTurnContext(
            userMessage = "hello",
            recentMessages = listOf(com.example.data.ChatMessage(role = "USER", text = "hi")),
            isFirstTurnOnSocket = true,
            date = Date(1797739560000L),
        )
        assertTrue(firstTurnCtx.contains("Now:"))
        assertTrue(firstTurnCtx.contains("Recent:"))

        val warmChitChatCtx = ai.buildCompactTurnContext(
            userMessage = "kya kar rahi ho?",
            recentMessages = listOf(com.example.data.ChatMessage(role = "USER", text = "hi")),
            isFirstTurnOnSocket = false,
            date = Date(1797739560000L),
        )
        assertEquals("", warmChitChatCtx)

        val warmTimeQueryCtx = ai.buildCompactTurnContext(
            userMessage = "abhi kitne baje hain?",
            recentMessages = emptyList(),
            isFirstTurnOnSocket = false,
            date = Date(1797739560000L),
        )
        assertTrue(warmTimeQueryCtx.contains("Now:"))
        println("AUDIT_STABLE_LIVE_WARM_SOCKET_OK")
    }

    @Test
    fun videoDownloaderLinkDetectionAndQualitySorting() {
        val igClip = "Look at this cool reel! https://www.instagram.com/reel/C8abc123XYZ/?igsh=foo)."
        val extractedIg = com.example.media.DiyaVideoDownloader.extractBestVideoUrl(igClip)
        assertEquals("https://www.instagram.com/reel/C8abc123XYZ/?igsh=foo", extractedIg)
        assertEquals(
            com.example.data.MediaPlatform.INSTAGRAM,
            com.example.media.DiyaVideoDownloader.classifyPlatform(extractedIg!!),
        )
        assertTrue(com.example.media.DiyaVideoDownloader.isAutoDetectableMediaUrl(extractedIg))

        val ytShort = "https://youtube.com/shorts/dQw4w9WgXcQ?si=test"
        assertEquals("dQw4w9WgXcQ", com.example.media.DiyaVideoDownloader.extractYouTubeVideoId(ytShort))
        assertEquals(
            com.example.data.MediaPlatform.YOUTUBE,
            com.example.media.DiyaVideoDownloader.classifyPlatform(ytShort),
        )

        val fbUrl = "https://fb.watch/abc123/"
        assertEquals(
            com.example.data.MediaPlatform.FACEBOOK,
            com.example.media.DiyaVideoDownloader.classifyPlatform(fbUrl),
        )
        assertTrue(com.example.media.DiyaVideoDownloader.isAutoDetectableMediaUrl(fbUrl))

        val genericWeb = "https://example.com/about"
        assertFalse(com.example.media.DiyaVideoDownloader.isAutoDetectableMediaUrl(genericWeb))
        assertTrue(com.example.media.DiyaVideoDownloader.isAutoDetectableMediaUrl("https://cdn.site.com/clip.mp4?token=1"))

        val sorted = com.example.media.DiyaVideoDownloader.sortOptionsHighestFirst(
            listOf(
                com.example.data.VideoQualityOption(
                    id = "360", label = "360p", shortTag = "360p", height = 360, qualityScore = 3600,
                    downloadUrl = "https://example.com/360.mp4",
                ),
                com.example.data.VideoQualityOption(
                    id = "audio", label = "Audio Only", shortTag = "M4A", height = 0, qualityScore = 500,
                    downloadUrl = "https://example.com/audio.m4a", isAudioOnly = true,
                ),
                com.example.data.VideoQualityOption(
                    id = "2160", label = "2160p 4K", shortTag = "2160p", height = 2160, qualityScore = 21600,
                    downloadUrl = "https://example.com/2160.mp4",
                ),
                com.example.data.VideoQualityOption(
                    id = "1080", label = "1080p", shortTag = "1080p", height = 1080, qualityScore = 10800,
                    downloadUrl = "https://example.com/1080.mp4",
                ),
            ),
        )
        assertEquals("2160", sorted.first().id)
        assertTrue(sorted.first().isHighestRecommended)
        assertFalse(sorted[1].isHighestRecommended)
        assertTrue(sorted.last().isAudioOnly)
        println("AUDIT_VIDEO_DOWNLOADER_OK: count=${sorted.size}")
    }

    @Test
    fun enhancedPersonasAndInlineLiveWebSearchAreConfigured() {
        val ai = DiyaAiEngine()
        val gfInstr = ai.buildPersonaInstruction(LocalAppConfig(personaMode = PersonaMode.GF.name))
        assertTrue(gfInstr.contains("affectionate", ignoreCase = true))
        assertTrue(gfInstr.contains("jealousy", ignoreCase = true))

        val nautankiInstr = ai.buildPersonaInstruction(LocalAppConfig(personaMode = PersonaMode.NAUTANKI.name))
        assertTrue(nautankiInstr.contains("Nautanki"))
        assertTrue(nautankiInstr.contains("dramatic", ignoreCase = true))

        PersonaMode.entries.forEach { mode ->
            val instr = ai.buildPersonaInstruction(LocalAppConfig(personaMode = mode.name, customPersonaPrompt = "Sharp storyteller"))
            if (mode == PersonaMode.CUSTOM) {
                assertTrue("Expected custom prompt included", instr.contains("Sharp storyteller"))
            } else {
                assertTrue("Expected rich persona text for ${mode.name}", instr.length >= 60)
            }
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveSession = com.example.ai.DiyaLiveSession(
            context = context,
            aiEngine = ai,
            onTranscriptUpdate = { _, _ -> },
            onTurnFinished = { _, _ -> },
            onToolCall = { _, _ -> "" },
        )
        val payload = liveSession.buildSetupPayload("gemini-2.5-flash-native-audio-preview-12-2025")
        assertTrue("Live setup payload must declare web_search tool", payload.contains("\"web_search\""))
        assertTrue("Live setup payload must instruct inline web search", payload.contains("LIVE INTERNET SEARCH RULE"))
        assertTrue("Live setup payload must enforce voice note vs text rule", payload.contains("WHATSAPP VOICE NOTE VS TEXT RULE"))
        println("AUDIT_LIVE_SEARCH_AND_PERSONAS_OK")
    }

    @Test
    fun whatsappVoiceNoteIntentAndMessageParsingWorkAcrossWordOrders() {
        assertTrue(DiyaActionExecutor.isVoiceNoteIntent("Rahul ko voice message bhej do hi bro"))
        assertTrue(DiyaActionExecutor.isVoiceNoteIntent("hi bro bolke Rahul ko voice note bhejo"))
        assertTrue(DiyaActionExecutor.isVoiceNoteIntent("राहुल को वॉइस मैसेज भेज दो हाय ब्रो"))
        assertTrue(DiyaActionExecutor.isVoiceNoteIntent("send audio message to Aman saying I am coming"))
        assertFalse(DiyaActionExecutor.isVoiceNoteIntent("Rahul ko text message bhej do hi bro"))
        assertFalse(DiyaActionExecutor.isVoiceNoteIntent("Rahul ko call laga do"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val hub = NativeEngineHub(context)
        val exec = DiyaActionExecutor(context, hub)

        val (c1, m1) = exec.cleanWhatsAppMessageParts("Rahul ko voice message bhej do hi bro", "")
        assertEquals("Rahul", c1)
        assertEquals("hi bro", m1)

        val (c2, m2) = exec.cleanWhatsAppMessageParts("Rahul ko hi bro karke voice message bhej do", "")
        assertEquals("Rahul", c2)
        assertEquals("hi bro", m2)

        val (c3, m3) = exec.cleanWhatsAppMessageParts("hi bro bolke Rahul ko voice note bhej do", "")
        assertEquals("Rahul", c3)
        assertEquals("hi bro", m3)

        val (c4, m4) = exec.cleanWhatsAppMessageParts("राहुल को वॉइस मैसेज भेज दो हाय ब्रो", "")
        assertEquals("राहुल", c4)
        assertEquals("हाय ब्रो", m4)

        val (c5, m5) = exec.cleanWhatsAppMessageParts("Rahul", "hi bro")
        assertEquals("Rahul", c5)
        assertEquals("hi bro", m5)

        println("AUDIT_VOICE_NOTE_PARSING_OK: ($c1|$m1) ($c2|$m2) ($c3|$m3) ($c4|$m4)")
    }

    @Test
    fun videoDownloaderAllSiteExtractorsAndHelpers() {
        val dl = com.example.media.DiyaVideoDownloader

        // Instagram shortcodes (including tracking query params & share redirects)
        assertEquals("C8abc123XYZ", dl.extractInstagramShortcode("https://www.instagram.com/reel/C8abc123XYZ/?igsh=Wd0cG8waXUzMmMxNw=="))
        assertEquals("DB99_xy-12", dl.extractInstagramShortcode("https://instagram.com/reels/DB99_xy-12/"))
        assertEquals("C_post001", dl.extractInstagramShortcode("https://www.instagram.com/p/C_post001/?utm_source=ig_web"))
        assertEquals("C_tv999", dl.extractInstagramShortcode("https://www.instagram.com/user123/tv/C_tv999/"))
        assertEquals(null, dl.extractInstagramShortcode("https://www.instagram.com/share/reel/BAL123456/"))

        // Double-escaped Meta JSON unescaping & extraction
        val escapedIg = """{"data":{"video_url":"https:\/\/scontent.cdninstagram.com\/v\/t50\/clip.mp4?_nc_ht=scontent\u0026oe=6789\u0026oh=abcd"}}"""
        val extracted = dl.extractAllMp4Urls(escapedIg)
        assertTrue("Expected extracted IG MP4, got $extracted", extracted.any { it.contains("scontent.cdninstagram.com") && it.contains("&oe=6789&oh=abcd") })

        val fbBlob = """{"playable_url_quality_hd":"https:\/\/video.xx.fbcdn.net\/o1\/v\/t2\/f2\/m69\/hd_video.mp4?efg=1\u0026bytestart=0\u0026byteend=100","browser_native_hd_url":"https:\/\/video.xx.fbcdn.net\/o1\/v\/t2\/f2\/m69\/full_hd.mp4?efg=1\u0026oh=xyz"}"""
        val fbMp4s = dl.extractAllMp4Urls(fbBlob)
        assertEquals(1, fbMp4s.size)
        assertTrue("Should prefer non-fragment MP4 over bytestart chunk", fbMp4s.first().contains("full_hd.mp4"))

        // Escaped percent encoding
        val unescaped = dl.unescapeMediaUrl("""https:\/\/site.com\/a.mp4?u=https\u00253A\u00252F\u00252Fcdn.example\u0026x=1&amp;y=2""")
        assertEquals("https://site.com/a.mp4?u=https://cdn.example&x=1&y=2", unescaped)

        // New platform classification & auto-detection
        assertEquals(com.example.data.MediaPlatform.THREADS, dl.classifyPlatform("https://www.threads.net/@user/post/C12345"))
        assertTrue(dl.isAutoDetectableMediaUrl("https://www.threads.com/@user/post/C12345"))
        assertEquals(com.example.data.MediaPlatform.PINTEREST, dl.classifyPlatform("https://pin.it/abc123"))
        assertEquals("987654321", dl.extractPinterestPinId("https://www.pinterest.com/pin/987654321/"))
        assertTrue(dl.isAutoDetectableMediaUrl("https://www.dailymotion.com/video/x84sh87"))
        assertEquals("x84sh87", dl.extractDailymotionVideoId("https://dai.ly/x84sh87"))

        // tikwm relative URL normalization
        assertEquals("https://www.tikwm.com/video/media/hdplay/123.mp4", dl.normalizeTikWmUrl("/video/media/hdplay/123.mp4"))
        assertEquals("https://cdn.tiktokcdn.com/vid.mp4", dl.normalizeTikWmUrl("https://cdn.tiktokcdn.com/vid.mp4"))

        // WebView sniffer filter sanity checks
        val sniffer = com.example.media.DiyaWebVideoSniffer
        assertTrue(sniffer.isLikelyVideoStreamUrl("https://scontent.cdninstagram.com/v/t50.2886-16/video.mp4?oe=123"))
        assertTrue(sniffer.isLikelyVideoStreamUrl("https://v1.pinimg.com/videos/mc/720p/ab/cd/ef.mp4"))
        assertFalse(sniffer.isLikelyVideoStreamUrl("https://static.cdninstagram.com/rsrc.php/v3/ab/bundle.js"))
        assertFalse(sniffer.isLikelyVideoStreamUrl("https://example.com/playlist.m3u8"))
        assertFalse(sniffer.isLikelyVideoStreamUrl("https://scontent.cdninstagram.com/v/t50/clip.mp4?mime=audio"))
        println("AUDIT_ALL_SITE_DOWNLOADER_OK: fb=${fbMp4s.size}")
    }

    @Test
    fun webStudioCustomGenerationParsersAndConfig() {
        val ai = DiyaAiEngine()

        // 1) Delimited plain-text output (multi-file & HTML with JS escapes preserved!)
        val delimitedHtml = """
            ===TITLE===
            IronPulse Gym
            ===SUMMARY===
            Aapke liye custom dark neon gym website banayi hai.
            ===FILE: index.html===
            <!DOCTYPE html>
            <html lang="en"><head><title>IronPulse Gym</title></head>
            <body><h1>IronPulse</h1><script>const msg = "Welcome\nAthlete!"; console.log(msg);</script></body>
            </html>
            ===END_FILE===
        """.trimIndent()
        val p1 = ai.parseWebProjectOutput(delimitedHtml, com.example.data.WebStack.HTML)
        assertEquals("IronPulse Gym", p1.title)
        assertEquals(1, p1.files.size)
        assertEquals("index.html", p1.files.first().path)
        assertTrue(p1.files.first().content.contains("""const msg = "Welcome\nAthlete!";"""))

        // 2) Multi-file Node.js delimited output
        val delimitedNode = """
            ===TITLE===
            Cafe API
            ===SUMMARY===
            Express backend aur live frontend ready hai.
            ===FILE: server.js===
            const express = require('express');
            const app = express();
            app.get('/api/menu', (req, res) => res.json([{ name: 'Latte' }]));
            app.listen(3000);
            ===END_FILE===
            ===FILE: public/index.html===
            <!DOCTYPE html><html><head><title>Cafe API</title></head><body><h1>Menu</h1></body></html>
            ===END_FILE===
        """.trimIndent()
        val p2 = ai.parseWebProjectOutput(delimitedNode, com.example.data.WebStack.NODEJS)
        assertEquals(2, p2.files.size)
        assertEquals("server.js", p2.files[0].path)
        assertEquals("public/index.html", p2.files[1].path)

        // 3) Markdown fenced HTML fallback
        val fenced = "Here is your custom bakery site:\n```html\n<!DOCTYPE html><html><head><title>Sweet Crumbs</title></head><body><h1>Fresh Bread Every Morning</h1></body></html>\n```"
        val p3 = ai.parseWebProjectOutput(fenced, com.example.data.WebStack.HTML)
        assertEquals(1, p3.files.size)
        assertTrue(p3.files.first().content.contains("Sweet Crumbs"))

        // 4) Rebuild intent detection (natural Hinglish & English new builds vs small edits)
        assertTrue(ai.wantsFullWebsiteRebuild("ek gym ki website banao"))
        assertTrue(ai.wantsFullWebsiteRebuild("build a website for my cafe"))
        assertTrue(ai.wantsFullWebsiteRebuild("naya website banao"))
        assertFalse(ai.wantsFullWebsiteRebuild("header ka color red kar do"))
        assertFalse(ai.wantsFullWebsiteRebuild("add a dark mode button"))

        // 5) Model-safe generationConfig (Gemini 4 LOW thinking, Gemini 2.0 8192 cap, Gemma no responseMimeType)
        val g4 = ai.buildGeminiGenConfig("gemini-4-hydrogen", 16384, jsonMime = false, allowThinkingConfig = true)
        assertEquals(16384, g4.getInt("maxOutputTokens"))
        assertEquals("LOW", g4.getJSONObject("thinkingConfig").getString("thinkingLevel"))

        val g20 = ai.buildGeminiGenConfig("gemini-2.0-flash", 16384, jsonMime = true, allowThinkingConfig = true)
        assertEquals(8192, g20.getInt("maxOutputTokens"))
        assertEquals("application/json", g20.getString("responseMimeType"))

        val gemma = ai.buildGeminiGenConfig("gemma-3-27b-it", 16384, jsonMime = true, allowThinkingConfig = true)
        assertEquals(8192, gemma.getInt("maxOutputTokens"))
        assertFalse(gemma.has("responseMimeType"))
        assertFalse(gemma.has("thinkingConfig"))
        println("AUDIT_WEB_STUDIO_FIX_OK")
    }

    @Test
    fun stopAndBackReflexAndAbortFlagTest() {
        val helper = com.example.voice.DiyaWakeSleepHelper
        val stopOnly = com.example.voice.DiyaWakeSleepHelper.StopCommand.STOP_ONLY
        val stopAndBack = com.example.voice.DiyaWakeSleepHelper.StopCommand.STOP_AND_BACK
        val none = com.example.voice.DiyaWakeSleepHelper.StopCommand.NONE

        // Instant STOP triggers across English, Hinglish, and Hindi
        assertEquals(stopOnly, helper.parseStopOrBackCommand("ruk ja"))
        assertEquals(stopOnly, helper.parseStopOrBackCommand("रुक जा"))
        assertEquals(stopOnly, helper.parseStopOrBackCommand("diya ruk ja"))
        assertEquals(stopOnly, helper.parseStopOrBackCommand("are saala ruk ja"))
        assertEquals(stopOnly, helper.parseStopOrBackCommand("mat click kar"))
        assertEquals(stopOnly, helper.parseStopOrBackCommand("mat tip"))
        assertEquals(stopOnly, helper.parseStopOrBackCommand("stop clicking"))
        assertEquals(stopOnly, helper.parseStopOrBackCommand("टिपना बंद कर"))

        // Instant STOP + BACK triggers
        assertEquals(stopAndBack, helper.parseStopOrBackCommand("ruk ja aur back ho"))
        assertEquals(stopAndBack, helper.parseStopOrBackCommand("रुक जा और वापस जा"))
        assertEquals(stopAndBack, helper.parseStopOrBackCommand("stop it and go back"))
        assertEquals(stopAndBack, helper.parseStopOrBackCommand("bas kar peeche jao"))

        // Guarded hardware/media phrases must NOT trigger screen-stop reflex
        assertEquals(none, helper.parseStopOrBackCommand("gaana band karo"))
        assertEquals(none, helper.parseStopOrBackCommand("alarm band karo"))
        assertEquals(none, helper.parseStopOrBackCommand("screen recording stop"))
        assertEquals(none, helper.parseStopOrBackCommand("torch band kar"))
        assertEquals(none, helper.parseStopOrBackCommand("call cut kar"))

        // looksLikeAssistantCommand catches stop/back commands
        assertTrue(helper.looksLikeAssistantCommand("रुक जा"))
        assertTrue(helper.looksLikeAssistantCommand("mat click kar"))
        assertTrue(helper.looksLikeAssistantCommand("back ho"))

        // Expanded UI BACK phrases
        assertEquals(com.example.voice.DiyaWakeSleepHelper.UiNavCommand.GlobalNav("BACK"), helper.parseUiNavigationCommand("back ho"))
        assertEquals(com.example.voice.DiyaWakeSleepHelper.UiNavCommand.GlobalNav("BACK"), helper.parseUiNavigationCommand("wapas jao"))
        assertEquals(com.example.voice.DiyaWakeSleepHelper.UiNavCommand.GlobalNav("BACK"), helper.parseUiNavigationCommand("वापस आओ"))
        assertEquals(com.example.voice.DiyaWakeSleepHelper.UiNavCommand.GlobalNav("BACK"), helper.parseUiNavigationCommand("बैक हो"))

        // Accessibility hard abort flag lifecycle
        val svcCls = com.example.automation.DiyaAccessibilityService
        svcCls.cancelPendingAutomationWatchers()
        assertTrue(svcCls.automationAbortFlag)
        assertTrue(svcCls.isAutomationAborted())
        assertFalse(svcCls.hasActiveWatcher())
        svcCls.clearAutomationAbort()
        assertFalse(svcCls.automationAbortFlag)
        assertFalse(svcCls.isAutomationAborted())
        println("AUDIT_STOP_AND_BACK_REFLEX_OK")
    }

    @Test
    fun youtubeHttp403RangeHelpersTest() {
        val dl = com.example.media.DiyaVideoDownloader
        assertTrue(dl.isYouTubeStreamUrl("https://rr4---sn-abc.googlevideo.com/videoplayback?expire=123&itag=137"))
        assertTrue(dl.isYouTubeStreamUrl("https://www.youtube.com/videoplayback?itag=22"))
        assertFalse(dl.isYouTubeStreamUrl("https://scontent.cdninstagram.com/v/t50/video.mp4"))

        assertEquals(104857600L, dl.parseContentRangeTotal("bytes 0-4194303/104857600"))
        assertEquals(524288L, dl.parseContentRangeTotal("bytes 0-524287/524288"))
        assertEquals(-1L, dl.parseContentRangeTotal("bytes 0-10/*"))
        assertEquals(-1L, dl.parseContentRangeTotal(null))

        val r1 = dl.appendGoogleVideoRangeParam("https://rr1.googlevideo.com/videoplayback?itag=137", 0L, 4194303L)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=137&range=0-4194303", r1)
        val r2 = dl.appendGoogleVideoRangeParam(r1, 4194304L, 8388607L)
        assertEquals(r1, r2)
        val r3 = dl.appendGoogleVideoRangeParam("https://example.com/clip.mp4", 0L, 100L)
        assertEquals("https://example.com/clip.mp4", r3)
        println("AUDIT_YT_403_RANGE_HELPERS_OK")
    }
}
