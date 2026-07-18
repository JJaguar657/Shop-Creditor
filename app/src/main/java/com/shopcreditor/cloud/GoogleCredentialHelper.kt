package com.shopcreditor.cloud

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

object GoogleCredentialHelper {
    suspend fun getIdToken(context:Context):String {
        val resourceId=context.resources.getIdentifier("default_web_client_id","string",context.packageName)
        check(resourceId!=0){"Google Sign-In configuration is missing. Replace google-services.json after enabling Google in Firebase."}
        val clientId=context.getString(resourceId)
        check(clientId.isNotBlank()){"Google Sign-In client ID is missing"}
        // This is an explicit button flow, so use Google's dedicated option rather
        // than the passive bottom-sheet option that may return NoCredentialException.
        val option=GetSignInWithGoogleOption.Builder(clientId).build()
        val result=CredentialManager.create(context).getCredential(
            context,
            GetCredentialRequest.Builder().addCredentialOption(option).build(),
        )
        val credential=result.credential
        check(credential is CustomCredential && credential.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL){"The selected credential is not a Google account"}
        return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }
}
