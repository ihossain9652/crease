package com.crease.app

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

/** Google sign-in through Credential Manager, handed to Firebase Auth. Returns an error message or null. */
object GoogleSignIn {
    suspend fun signIn(ctx: Context): String? = try {
        val clientId = ctx.getString(R.string.default_web_client_id)
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val req = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val res = CredentialManager.create(ctx).getCredential(ctx, req)
        val cred = res.credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            null
        } else "Google didn't return an account"
    } catch (e: GetCredentialCancellationException) {
        null
    } catch (e: Exception) {
        e.message ?: "Sign-in failed"
    }

    suspend fun clear(ctx: Context) {
        runCatching { CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest()) }
    }
}
