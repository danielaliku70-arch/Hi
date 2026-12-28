package com.example.data

import java.security.MessageDigest
import java.security.SecureRandom

data class MathHumanChallenge(
    val prompt: String,
    val expectedAnswer: Int,
    val options: List<Int>
)

data class SliderHumanChallenge(
    val targetPercent: Int,
    val tolerancePercent: Int = 7
)

object VerificationEngine {
    private val random = SecureRandom()

    const val OTP_TTL_MS = 5 * 60 * 1000L
    const val RESEND_COOLDOWN_MS = 30 * 1000L
    const val MAX_OTP_ATTEMPTS = 5

    fun generateOtpCode(): String {
        val value = random.nextInt(1_000_000)
        return value.toString().padStart(6, '0')
    }

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashOtp(code: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$salt:${code.trim()}".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyOtpHash(inputCode: String, salt: String, expectedHashHex: String): Boolean {
        val clean = inputCode.filter(Char::isDigit)
        if (clean.length != 6 || salt.isBlank() || expectedHashHex.isBlank()) return false
        val actual = hashOtp(clean, salt).toByteArray(Charsets.UTF_8)
        val expected = expectedHashHex.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actual, expected)
    }

    fun generateSliderChallenge(): SliderHumanChallenge {
        val target = 22 + random.nextInt(62) // 22..83 inclusive
        return SliderHumanChallenge(targetPercent = target, tolerancePercent = 7)
    }

    fun isSliderAligned(sliderPercent: Float, challenge: SliderHumanChallenge): Boolean {
        return kotlin.math.abs(sliderPercent - challenge.targetPercent.toFloat()) <= challenge.tolerancePercent.toFloat()
    }

    fun generateMathChallenge(): MathHumanChallenge {
        val a = 4 + random.nextInt(14)
        val b = 3 + random.nextInt(9)
        val answer = a + b
        val distractors = mutableSetOf<Int>()
        while (distractors.size < 3) {
            val offset = listOf(-4, -3, -2, -1, 1, 2, 3, 4, 5).random()
            val candidate = (answer + offset).coerceAtLeast(1)
            if (candidate != answer) distractors.add(candidate)
        }
        val options = (distractors + answer).shuffled()
        return MathHumanChallenge(
            prompt = "What is $a + $b?",
            expectedAnswer = answer,
            options = options
        )
    }
}
