package com.voiceludo.app.net

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider

// ============================================================================
// "Continue with Google" — asal Google login.
//
// Flow: phone ka Google account chooser -> Google ID token -> Firebase Auth mein
// sign-in -> Firebase ID token -> yahi token BackendClient.socialLogin() se server
// ko jata hai (server khud verify karta hai, dekhein backend social.go).
//
// WEB_CLIENT_ID = Firebase/Google Cloud ka "Web client" ID (google-services.json mein
// client_type 3). Isay Android client ID se confuse mat karna.
// ============================================================================
object GoogleSignInHelper {

    private const val WEB_CLIENT_ID =
        "111750442991-huq2nn4usev8vhdremgltmjjhvlfo44e.apps.googleusercontent.com"

    /** Success par Firebase ID token aur (agar mile) email wapis deta hai. */
    suspend fun signIn(
        activityContext: Context,
        onSuccess: (firebaseIdToken: String, email: String) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val credentialManager = CredentialManager.create(activityContext)
            // GetSignInWithGoogleOption = "Sign in with Google" button wala flow. Ye har
            // Google account dikhata hai (naye/unauthorized bhi) aur button-tap ke liye
            // Google ka recommended tareeqa hai. Purana GetGoogleIdOption "no credentials"
            // de deta tha jab account pehle kabhi is app se authorize nahi hua tha.
            val option = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val result = credentialManager.getCredential(context = activityContext, request = request)
            val credential = result.credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                onError("Google login: unexpected response. Please try again.")
                return
            }
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
            firebaseFinish(googleToken.idToken, googleToken.id, onSuccess, onError)
        } catch (e: GetCredentialCancellationException) {
            onError("Google login cancelled.")
        } catch (e: NoCredentialException) {
            // Naya tareeqa (Credential Manager) account nahi dikha saka — purane Google login (account chooser) se try
            legacySignIn(activityContext, onSuccess, onError)
        } catch (e: GoogleIdTokenParsingException) {
            onError("Google login failed: invalid Google response.")
        } catch (e: GetCredentialException) {
            // KUCH phones par (purani Google Play services, kuch Chinese / Huawei / Honor ROM, ya Play Services band)
            // naya Credential Manager hota hi nahi: "getCredentialAsync no provider dependencies found".
            // Un par PURANA Google login chalate hain — wahi Gmail account chunne wali screen aati hai.
            if (e is GetCredentialProviderConfigurationException || e is GetCredentialUnsupportedException ||
                (e.message ?: "").contains("provider", ignoreCase = true)
            ) legacySignIn(activityContext, onSuccess, onError)
            else onError("Google login failed: ${e.message ?: e.type}")
        } catch (e: Exception) {
            onError("Google login failed: ${e.message ?: "unknown error"}")
        }
    }

    // Google ka ID token -> Firebase sign-in -> Firebase ID token (server isi ko verify karta hai)
    private fun firebaseFinish(googleIdToken: String, googleEmail: String, onSuccess: (String, String) -> Unit, onError: (String) -> Unit) {
        val auth = FirebaseAuth.getInstance()
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
        auth.signInWithCredential(firebaseCredential).addOnCompleteListener { signInTask ->
            val user = auth.currentUser
            if (!signInTask.isSuccessful || user == null) {
                onError("Google login failed: ${signInTask.exception?.message ?: "unknown error"}")
                return@addOnCompleteListener
            }
            user.getIdToken(true).addOnCompleteListener { tokenTask ->
                val idToken = tokenTask.result?.token
                if (tokenTask.isSuccessful && !idToken.isNullOrBlank()) {
                    onSuccess(idToken, user.email ?: googleEmail)
                } else {
                    onError("Google login failed: could not get login token.")
                }
            }
        }
    }

    private fun Context.findActivity(): ComponentActivity? {
        var c: Context? = this
        while (c is ContextWrapper) {
            if (c is ComponentActivity) return c
            c = c.baseContext
        }
        return null
    }

    // PURANA Google login (GoogleSignIn) — jin phones par Credential Manager nahi. Gmail account chunne ki screen
    // khulti hai, phir wahi Firebase wala raasta.
    private fun legacySignIn(ctx: Context, onSuccess: (String, String) -> Unit, onError: (String) -> Unit) {
        val act = ctx.findActivity()
        if (act == null) {
            onError("Google login failed. Please try again.")
            return
        }
        val gapi = GoogleApiAvailability.getInstance()
        val gms = try { gapi.isGooglePlayServicesAvailable(act) } catch (_: Throwable) { ConnectionResult.SERVICE_MISSING }
        if (gms != ConnectionResult.SUCCESS) {
            // Play Services purani / band ho to Google khud "Update" ka dialog dikhata hai
            try { if (gapi.isUserResolvableError(gms)) gapi.getErrorDialog(act, gms, 9001)?.show() } catch (_: Throwable) { }
            onError("Google login needs Google Play services, which is missing or outdated on this phone. Please update Google Play services, or use Login with Gmail / Facebook.")
            return
        }
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(WEB_CLIENT_ID).requestEmail().build()
        val client = GoogleSignIn.getClient(act, gso)
        lateinit var launcher: ActivityResultLauncher<Intent>
        launcher = act.activityResultRegistry.register("gsi_legacy_" + System.nanoTime(), ActivityResultContracts.StartActivityForResult()) { res ->
            try { launcher.unregister() } catch (_: Throwable) { }
            try {
                val acc = GoogleSignIn.getSignedInAccountFromIntent(res.data).getResult(ApiException::class.java)
                val tok = acc?.idToken
                if (tok.isNullOrBlank()) onError("Google login failed: could not get Google token.")
                else firebaseFinish(tok, acc?.email ?: "", onSuccess, onError)
            } catch (e: ApiException) {
                onError(
                    when (e.statusCode) {
                        12501 -> "Google login cancelled."
                        10 -> "Google login failed (code 10): this app's SHA-1 is not added in Firebase."
                        7 -> "Google login failed: no internet. Please try again."
                        else -> "Google login failed (code ${e.statusCode}). Please try again."
                    }
                )
            } catch (e: Exception) {
                onError("Google login failed: ${e.message ?: "unknown error"}")
            }
        }
        // Pehle sign-out: har dafa account chunne ki screen aaye (pichla account khud na chun le)
        client.signOut().addOnCompleteListener {
            try { launcher.launch(client.signInIntent) } catch (e: Exception) { onError("Google login failed: ${e.message ?: "unknown error"}") }
        }
    }

    /** Logout par Firebase ka local session bhi saaf kar dene ke liye. */
    fun signOut() {
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (_: Exception) {
        }
    }
}
