package com.example.gbgallery.ViewModels

import android.annotation.SuppressLint
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gbgallery.DataClasses.Media
import com.example.gbgallery.DataClasses.User
import com.example.gbgallery.FireBaseLogics.FirestoreHelper
import com.google.firebase.ktx.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.DocumentChange
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class authenticationViewModel(
    private val auth: FirebaseAuth = Firebase.auth
) : ViewModel() {

    //Variable to store authetication issues
    private val _authError = MutableStateFlow<String>("")
    val authError = _authError.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    fun changeLoadingState(newState: Boolean) {
        _isLoading.value = newState
    }

    fun createUserWithEmailAndPassword(
        email: String,
        password: String,
        onSignUpSuccess: () -> Unit,
        onSignUpFail: () -> Unit,
        onVerificationSent: () -> Unit
    ) {
        viewModelScope.launch {
            try {
                auth.createUserWithEmailAndPassword(email, password)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            val user = auth.currentUser
                            if (user != null) {
                                user.sendEmailVerification()
                                    .addOnCompleteListener { verificationTask ->
                                        if (verificationTask.isSuccessful) {
                                            onVerificationSent() // Notify verification email is sent

                                            // Add user to Firestore
                                            val newUser = User(
                                                uid = user.uid,
                                                userName = email.split("@")[0],
                                                password = password,
                                            )
                                            addUserToFirestore(newUser)
                                        } else {
                                            onSignUpFail() // Handle failure to send verification email
                                            _authError.value =
                                                verificationTask.exception?.message.toString()
                                        }
                                    }
                            }
                            onSignUpSuccess() // Call success callback
                        } else {
                            onSignUpFail() // Handle sign-up failure
                            _authError.value = task.exception?.message.toString()
                        }
                    }
            } catch (e: Exception) {
                Log.d("Error", "Error during sign-up: ${e.message}")
            }
        }
    }

    // Sign In to firebase
    fun singInWithEmailAndPassword(
        email: String,
        password: String,
        onloginsuccess: () -> Unit,
        onloginfail: () -> Unit
    ) {
        viewModelScope.launch {
            try {
                auth.signInWithEmailAndPassword(email, password)
                    .addOnCompleteListener {
                        if (it.isSuccessful) {
                            onloginsuccess()

                        } else {
                            onloginfail()
                            _authError.value = it.exception?.message.toString()


                        }

                    }
            } catch (e: Exception) {
                // Log or handle the error
                Log.d("", "singinwithemailandpassword: ")
            }
        }
    }

    // Google Sign In
    fun signInWithGoogle(
        idToken: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                val credential = GoogleAuthProvider.getCredential(idToken, null)
                auth.signInWithCredential(credential)
                    .addOnCompleteListener { task ->
                        _isLoading.value = false
                        if (task.isSuccessful) {
                            Log.d("GoogleSignIn", "signInWithCredential:success")
                            onSuccess()
                        } else {
                            Log.w("GoogleSignIn", "signInWithCredential:failure", task.exception)
                            _authError.value = task.exception?.message.toString()
                            onFailure(task.exception?.message ?: "Google sign-in failed")
                        }
                    }
            } catch (e: Exception) {
                _isLoading.value = false
                Log.e("GoogleSignIn", "Error during Google sign-in", e)
                _authError.value = e.message.toString()
                onFailure(e.message ?: "An error occurred")
            }
        }
    }



    // Add User to fireStore
    @SuppressLint("StaticFieldLeak")
    val db = FirestoreHelper.instance

    fun addUserToFirestore(user: User) {
        Log.d("Firebase", "addUserToFirestore:Fuckoff ")
        db.collection("users") // "users" is the Firestore collection name
            .add(user)
            .addOnSuccessListener { documentReference ->
                Log.d("Firebase", "User added with ID: ${documentReference.id}")

            }
            .addOnFailureListener { e ->
                Log.e("Firebase", "Error adding user", e)
            }
    }

    fun addFilesToFirestore(file: Media) {
        Log.d("Firebase", "addUserToFirestore:Fuckoff ")
        auth.currentUser?.uid?.let {
            db.collection(it) // "users" is the Firestore collection name
                .add(file)
                .addOnSuccessListener { documentReference ->
                    Log.d("Firebase", "User added with ID: ${documentReference.id}")

                }
                .addOnFailureListener { e ->
                    Log.e("Firebase", "Error adding user", e)
                }
        }
    }

    fun fetchFilesInRealTime() {

        try {
            // Query 1: Messages where the current user is the receiver
            val MediaQuery =
                auth.currentUser?.uid?.let {
                    db.collection(it)

                }


            // Listen for receiver query
            MediaQuery?.addSnapshotListener { receiverSnapshots, error ->
                if (error != null) {
                    Log.e("ChatAppViewModel", "Error fetching messages: ${error.message}")
                    return@addSnapshotListener
                }

                receiverSnapshots?.let {
                    for (doc in it.documentChanges) {
                        processDocumentChange(doc)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ChatAppViewModel", "Error fetching messages: ${e.message}", e)
        } finally {

        }
    }

    private fun processDocumentChange(
        docChange: DocumentChange,
//        combinedChats: MutableMap<String, Message>
    ) {
        val doc = docChange.document
        val file = Media(
            type = doc.getString("type") ?: "",
            githubUrl = doc.getString("githubUrl") ?: "",
            uploadedToGithub = doc.getBoolean("uploadedToGithub") ?: false,
        )


        viewModelScope.launch {
            // Handle Live Document Changes..............
            when (docChange.type) {
                DocumentChange.Type.ADDED -> {
                    Log.d("Firebase", "File added: ${file.githubUrl}")
                    // TODO: Add logic to handle added files
                }

                DocumentChange.Type.MODIFIED -> {
                    Log.d("Firebase", "File modified: ${file.githubUrl}")
                    // TODO: Add logic to handle modified files
                }

                DocumentChange.Type.REMOVED -> {
                    Log.d("Firebase", "File removed: ${file.githubUrl}")
                    // TODO: Add logic to handle removed files
                }
            }
        }
    }
}