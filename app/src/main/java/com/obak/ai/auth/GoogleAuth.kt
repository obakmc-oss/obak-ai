package com.obak.ai.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/** Google থেকে পাওয়া লগইনের তথ্য। */
data class SignedInUser(val name: String, val email: String)

object GoogleAuth {
    /** Web application client ID এখানে বসান। দুটো quote চিহ্নের ভেতরে। */
    private const val WEB_CLIENT_ID = "244546631533-38tki8nk7nd6miqt5cmkmkujv1f63hej.apps.googleusercontent.com"

    private const val PREFS = "obak_auth"
    private const val KEY_NAME = "name"
    private const val KEY_EMAIL = "email"

    fun savedUser(context: Context): SignedInUser? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val email = p.getString(KEY_EMAIL, null) ?: return null
        return SignedInUser(p.getString(KEY_NAME, "") ?: "", email)
    }

    fun isSignedIn(context: Context): Boolean = savedUser(context) != null

    private fun save(context: Context, user: SignedInUser) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_NAME, user.name)
            .putString(KEY_EMAIL, user.email)
            .apply()
    }

    /** Google account picker খোলে। সফল হলে ব্যবহারকারীকে ফোনে সংরক্ষণ করে। */
    suspend fun signIn(activity: Activity): Result<SignedInUser> {
        return try {
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(WEB_CLIENT_ID)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val response = CredentialManager.create(activity).getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                val user = SignedInUser(name = google.displayName ?: "", email = google.id)
                save(activity, user)
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("Google login পাওয়া যায়নি"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}