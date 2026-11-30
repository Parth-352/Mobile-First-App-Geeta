package com.example.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Production Firebase Phone Number (SMS OTP) authentication helper.
 * Works alongside Google Sign-In on the exact same Firebase Auth UID so all Firestore
 * bookmarks, Ask Gita history, and Partner Portal rules apply seamlessly.
 */
object PhoneAuthHelper {

    private const val TAG = "PhoneAuthHelper"

    /**
     * Normalizes a user-entered country code and mobile number into strict E.164 format
     * (e.g. "+91" + "9876543210" -> "+919876543210"). Returns null if invalid.
     */
    fun normalizeE164(countryCodeInput: String, localNumberInput: String): String? {
        val rawNumber = localNumberInput.trim().replace(Regex("[\\s\\-()]"), "")
        if (rawNumber.startsWith("+")) {
            val digits = rawNumber.drop(1).filter { it.isDigit() }
            return if (digits.length in 10..15) "+$digits" else null
        }

        val cleanCodeDigits = countryCodeInput.filter { it.isDigit() }.ifBlank { "91" }
        val localDigits = rawNumber.filter { it.isDigit() }.trimStart('0')
        if (localDigits.length !in 7..13) return null
        val full = "+$cleanCodeDigits$localDigits"
        val totalDigits = cleanCodeDigits.length + localDigits.length
        return if (totalDigits in 10..15) full else null
    }

    /**
     * Initiates Firebase Phone Auth SMS OTP verification.
     * Supports instant auto-verification (SMS Retriever) as well as manual 6-digit OTP entry.
     */
    fun sendOtp(
        context: Context,
        e164PhoneNumber: String,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null,
        scope: CoroutineScope,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken?) -> Unit,
        onAutoVerifiedSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context.findActivityOrSelf() as? Activity
        if (activity == null) {
            onError("मोबाईल साइन इनसाठी अ‍ॅक्टिव्हिटी उपलब्ध नाही. कृपया पुन्हा प्रयत्न करा.")
            return
        }

        val auth = try {
            Firebase.auth
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Auth unavailable", e)
            onError("साइन इन सेवा सध्या उपलब्ध नाही.")
            return
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                Log.d(TAG, "Phone verification auto-completed.")
                signInWithPhoneCredential(
                    credential = credential,
                    scope = scope,
                    onSuccess = onAutoVerifiedSuccess,
                    onError = onError
                )
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.e(TAG, "Phone verification failed: ${e.message}", e)
                onError(mapPhoneAuthErrorToMarathi(e))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                Log.d(TAG, "OTP code sent to $e164PhoneNumber")
                onCodeSent(verificationId, token)
            }
        }

        try {
            val builder = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164PhoneNumber)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)
            if (resendToken != null) {
                builder.setForceResendingToken(resendToken)
            }
            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start verifyPhoneNumber", e)
            onError(mapPhoneAuthErrorToMarathi(e))
        }
    }

    /**
     * Verifies the 6-digit OTP entered by the user and signs into Firebase Auth.
     */
    fun verifyOtpCode(
        verificationId: String,
        otpCode: String,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanOtp = otpCode.filter { it.isDigit() }
        if (cleanOtp.length != 6) {
            onError("कृपया ६ अंकी वैध OTP प्रविष्ट करा.")
            return
        }
        try {
            val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
            signInWithPhoneCredential(
                credential = credential,
                scope = scope,
                onSuccess = onSuccess,
                onError = onError
            )
        } catch (e: Exception) {
            Log.e(TAG, "Invalid OTP credential creation", e)
            onError(mapPhoneAuthErrorToMarathi(e))
        }
    }

    private fun signInWithPhoneCredential(
        credential: PhoneAuthCredential,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        scope.launch {
            try {
                val authResult = Firebase.auth.signInWithCredential(credential).await()
                // Warm up the fresh Firebase ID token immediately
                runCatching { authResult.user?.getIdToken(false)?.await() }
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "signInWithCredential(phone) failed", e)
                onError(mapPhoneAuthErrorToMarathi(e))
            }
        }
    }

    private fun mapPhoneAuthErrorToMarathi(e: Throwable): String {
        val raw = e.message.orEmpty()
        val errorCode = (e as? FirebaseAuthException)?.errorCode.orEmpty()
        return when {
            e is FirebaseNetworkException || raw.contains("network", ignoreCase = true) ->
                "इंटरनेट कनेक्शन उपलब्ध नाही. कृपया नेटवर्क सुरू करून पुन्हा प्रयत्न करा."

            e is FirebaseTooManyRequestsException ||
                errorCode == "ERROR_TOO_MANY_REQUESTS" ||
                raw.contains("too many", ignoreCase = true) ->
                "खूप वेळा OTP विनंती केल्यामुळे तात्पुरती मर्यादा आली आहे. काही मिनिटांनी पुन्हा प्रयत्न करा."

            errorCode == "ERROR_OPERATION_NOT_ALLOWED" ||
                raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                raw.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ->
                "Firebase Console मध्ये Phone Sign-In अद्याप चालू केलेले नाही. कृपया Authentication → Sign-in method मध्ये 'Phone' सक्षम करा किंवा Google ने साइन इन करा."

            raw.contains("BILLING_NOT_ENABLED", ignoreCase = true) ->
                "लाइव्ह SMS OTP साठी Firebase प्रकल्पावर Phone Auth सेटअप आवश्यक आहे (किंवा Firebase Console मध्ये Test Phone Number जोडा)."

            errorCode == "ERROR_INVALID_VERIFICATION_CODE" ||
                raw.contains("verification code", ignoreCase = true) ->
                "प्रविष्ट केलेला OTP चुकीचा आहे. कृपया SMS मधील ६ अंकी कोड पुन्हा तपासा."

            errorCode == "ERROR_SESSION_EXPIRED" ||
                raw.contains("expired", ignoreCase = true) ->
                "OTP ची मुदत संपली आहे. कृपया 'पुन्हा OTP पाठवा' वर क्लिक करा."

            e is FirebaseAuthInvalidCredentialsException ->
                "कृपया वैध देश कोड (+91) आणि मोबाईल नंबर प्रविष्ट करा."

            else ->
                raw.takeIf { it.isNotBlank() }
                    ?: "मोबाईल नंबर पडताळणी करताना त्रुटी आली. कृपया पुन्हा प्रयत्न करा."
        }
    }
}
