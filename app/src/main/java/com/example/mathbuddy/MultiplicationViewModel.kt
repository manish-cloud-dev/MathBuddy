package com.example.mathbuddy

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class MultiplicationQuestion(
    val multiplicand: Int,
    val multiplier: Int
) {
    val product: Int get() = multiplicand * multiplier
}

sealed interface PracticeStage {
    data object SpeakingQuestion : PracticeStage
    data object Listening : PracticeStage
    data object Processing : PracticeStage
    data class ShowingResult(
        val isCorrect: Boolean,
        val spokenText: String? = null
    ) : PracticeStage
}

data class MultiplicationUiState(
    val question: MultiplicationQuestion = MultiplicationQuestion(2, 1),
    val stage: PracticeStage = PracticeStage.SpeakingQuestion,
    val score: Int = 0,
    val questionsAttempted: Int = 0
)

/**
 * Pure Kotlin parser for converting spoken SpeechRecognizer transcripts
 * (digits like "6" or words like "six", "twenty four", or common child speech homophones)
 * into an integer between 0 and 100.
 */
object NumberParser {
    private val singleWords = mapOf(
        "zero" to 0, "oh" to 0,
        "one" to 1, "won" to 1,
        "two" to 2, "to" to 2, "too" to 2,
        "three" to 3, "tree" to 3,
        "four" to 4, "for" to 4, "fore" to 4,
        "five" to 5,
        "six" to 6, "sex" to 6,
        "seven" to 7,
        "eight" to 8, "ate" to 8,
        "nine" to 9,
        "ten" to 10,
        "eleven" to 11,
        "twelve" to 12,
        "thirteen" to 13,
        "fourteen" to 14,
        "fifteen" to 15,
        "sixteen" to 16,
        "seventeen" to 17,
        "eighteen" to 18,
        "nineteen" to 19
    )

    private val tensWords = mapOf(
        "twenty" to 20,
        "thirty" to 30,
        "forty" to 40,
        "fourty" to 40,
        "fifty" to 50,
        "sixty" to 60,
        "seventy" to 70,
        "eighty" to 80,
        "ninety" to 90
    )

    fun parseSpokenNumber(input: String?): Int? {
        if (input.isNullOrBlank()) return null

        val normalized = input
            .lowercase(Locale.ENGLISH)
            .replace("-", " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .trim()

        // 1. Check for explicit numeric digits anywhere in the phrase (e.g., "6", "answer is 24")
        val digitMatch = Regex("\\b\\d+\\b").find(normalized)
        if (digitMatch != null) {
            return digitMatch.value.toIntOrNull()
        }

        // 2. Tokenize words and handle compound tens + ones (e.g., "twenty four" -> 24)
        val tokens = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }
        for (i in tokens.indices) {
            val token = tokens[i]

            if (token == "hundred" || (token == "one" && tokens.getOrNull(i + 1) == "hundred")) {
                return 100
            }

            val tensVal = tensWords[token]
            if (tensVal != null) {
                val nextToken = tokens.getOrNull(i + 1)
                val onesVal = if (nextToken != null) singleWords[nextToken] else null
                return if (onesVal != null && onesVal in 1..9) {
                    tensVal + onesVal
                } else {
                    tensVal
                }
            }

            val singleVal = singleWords[token]
            if (singleVal != null) {
                return singleVal
            }
        }

        return null
    }

    fun numberToIndianSpeechWord(number: Int): String {
        val ones = arrayOf(
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
            "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen",
            "seventeen", "eighteen", "nineteen"
        )
        val tens = arrayOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
        return when {
            number < 20 -> ones.getOrElse(number) { number.toString() }
            number == 100 -> "one hundred"
            number < 100 -> {
                val t = tens[number / 10]
                val o = number % 10
                if (o == 0) t else "$t ${ones[o]}"
            }
            else -> number.toString()
        }
    }
}

class MultiplicationViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val UTTERANCE_QUESTION = "UTTERANCE_QUESTION"
        private const val UTTERANCE_FEEDBACK = "UTTERANCE_FEEDBACK"
        private const val LISTENING_WINDOW_MS = 4500L
        private const val POST_TTS_PAUSE_MS = 1000L
        private const val AUTO_NEXT_DELAY_MS = 2000L

        const val MIN_TABLE = 2
        const val MAX_TABLE = 10
        const val MIN_MULTIPLIER = 1
        const val MAX_MULTIPLIER = 10
    }

    private val _uiState = MutableStateFlow(
        MultiplicationUiState(question = MultiplicationQuestion(MIN_TABLE, MIN_MULTIPLIER))
    )
    val uiState: StateFlow<MultiplicationUiState> = _uiState.asStateFlow()

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var hasStartedSession = false

    private var speechRecognizer: SpeechRecognizer? = null
    private var flowJob: Job? = null
    private var listeningTimeoutJob: Job? = null

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        val context = getApplication<Application>()
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val indianEnglish = Locale("en", "IN")
                val langResult = tts?.setLanguage(indianEnglish)
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                    langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts?.setLanguage(Locale.ENGLISH)
                }
                tts?.setSpeechRate(0.88f)
                tts?.setPitch(1.05f)
                setupTtsListener()
                isTtsReady = true

                if (hasStartedSession) {
                    speakCurrentQuestion()
                }
            }
        }
    }

    private fun setupTtsListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                viewModelScope.launch {
                    when (utteranceId) {
                        UTTERANCE_QUESTION -> {
                            delay(POST_TTS_PAUSE_MS)
                            startListeningWindow()
                        }

                        UTTERANCE_FEEDBACK -> {
                            delay(AUTO_NEXT_DELAY_MS)
                            nextQuestion()
                        }
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                viewModelScope.launch {
                    if (utteranceId == UTTERANCE_QUESTION) {
                        delay(POST_TTS_PAUSE_MS)
                        startListeningWindow()
                    } else if (utteranceId == UTTERANCE_FEEDBACK) {
                        delay(AUTO_NEXT_DELAY_MS)
                        nextQuestion()
                    }
                }
            }
        })
    }

    fun onPermissionGranted() {
        if (!hasStartedSession) {
            hasStartedSession = true
            if (isTtsReady) {
                speakCurrentQuestion()
            }
        }
    }
    fun getNextSequentialQuestion(current: MultiplicationQuestion): MultiplicationQuestion {
        return when {
            current.multiplier < MAX_MULTIPLIER -> {
                current.copy(multiplier = current.multiplier + 1)
            }
            current.multiplicand < MAX_TABLE -> {
                MultiplicationQuestion(
                    multiplicand = current.multiplicand + 1,
                    multiplier = MIN_MULTIPLIER
                )
            }
            else -> {
                // Completed 10 x 10; loop back to 2 x 1
                MultiplicationQuestion(
                    multiplicand = MIN_TABLE,
                    multiplier = MIN_MULTIPLIER
                )
            }
        }
    }

    fun repeatQuestion() {
        cancelActiveOperations()
        speakCurrentQuestion()
    }

    fun nextQuestion() {
        cancelActiveOperations()
        val next = getNextSequentialQuestion(_uiState.value.question)
        _uiState.update {
            it.copy(
                question = next,
                stage = PracticeStage.SpeakingQuestion
            )
        }
        speakCurrentQuestion()
    }

    private fun speakCurrentQuestion() {
        val current = _uiState.value.question
        _uiState.update { it.copy(stage = PracticeStage.SpeakingQuestion) }

        val firstWord = NumberParser.numberToIndianSpeechWord(current.multiplicand)
        val secondWord = NumberParser.numberToIndianSpeechWord(current.multiplier)
        // Always pronounce 'x' as "into" for Indian Class 1 curriculum
        val spokenPrompt = "$firstWord into $secondWord"

        if (isTtsReady && tts != null) {
            tts?.speak(spokenPrompt, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_QUESTION)
        } else {
            flowJob = viewModelScope.launch {
                delay(1500L)
                startListeningWindow()
            }
        }
    }

    private fun startListeningWindow() {
        val context = getApplication<Application>()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            evaluateSpokenCandidates(emptyList())
            return
        }

        destroySpeechRecognizer()
        _uiState.update { it.copy(stage = PracticeStage.Listening) }

        // Temporary volatile memory buffer (never written to disk)
        val tempAudioBuffer = java.io.ByteArrayOutputStream()

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) {
                    if (buffer != null && buffer.isNotEmpty()) {
                        tempAudioBuffer.write(buffer)
                    }
                }

                override fun onEndOfSpeech() {
                    _uiState.update { it.copy(stage = PracticeStage.Processing) }
                }

                override fun onError(error: Int) {
                    tempAudioBuffer.reset()
                    listeningTimeoutJob?.cancel()
                    evaluateSpokenCandidates(emptyList())
                }

                override fun onResults(results: Bundle?) {
                    tempAudioBuffer.reset()
                    listeningTimeoutJob?.cancel()
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    evaluateSpokenCandidates(matches)
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }

        speechRecognizer?.startListening(recognizerIntent)

        listeningTimeoutJob = viewModelScope.launch {
            delay(LISTENING_WINDOW_MS)
            if (_uiState.value.stage is PracticeStage.Listening) {
                _uiState.update { it.copy(stage = PracticeStage.Processing) }
                speechRecognizer?.stopListening()
            }
        }
    }

    internal fun evaluateSpokenCandidates(candidates: List<String>) {
        val question = _uiState.value.question
        val expectedProduct = question.product

        var parsedAnswer: Int? = null
        for (candidate in candidates) {
            val number = NumberParser.parseSpokenNumber(candidate)
            if (number != null) {
                parsedAnswer = number
                if (number == expectedProduct) break
            }
        }

        val isCorrect = parsedAnswer == expectedProduct
        val bestTranscript = candidates.firstOrNull()

        _uiState.update { state ->
            state.copy(
                stage = PracticeStage.ShowingResult(
                    isCorrect = isCorrect,
                    spokenText = bestTranscript
                ),
                score = if (isCorrect) state.score + 1 else state.score,
                questionsAttempted = state.questionsAttempted + 1
            )
        }

        speakResultFeedback(question = question, isCorrect = isCorrect)
    }

    private fun speakResultFeedback(question: MultiplicationQuestion, isCorrect: Boolean) {
        val firstWord = NumberParser.numberToIndianSpeechWord(question.multiplicand)
        val secondWord = NumberParser.numberToIndianSpeechWord(question.multiplier)
        val productWord = NumberParser.numberToIndianSpeechWord(question.product)

        val feedbackSpeech = if (isCorrect) {
            "Correct! The answer is $productWord"
        } else {
            "Oops! $firstWord into $secondWord is $productWord"
        }

        if (isTtsReady && tts != null) {
            tts?.speak(feedbackSpeech, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_FEEDBACK)
        } else {
            flowJob = viewModelScope.launch {
                delay(AUTO_NEXT_DELAY_MS)
                nextQuestion()
            }
        }
    }

    private fun cancelActiveOperations() {
        flowJob?.cancel()
        listeningTimeoutJob?.cancel()
        tts?.stop()
        destroySpeechRecognizer()
    }

    private fun destroySpeechRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
            // Ignore cleanup exceptions if service was already unbound
        } finally {
            speechRecognizer = null
        }
    }

    override fun onCleared() {
        cancelActiveOperations()
        tts?.shutdown()
        tts = null
        super.onCleared()
    }
}
