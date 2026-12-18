package com.example.data.repository

import com.example.data.local.UserDao
import com.example.data.local.UserEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

class UserRepository(private val userDao: UserDao) {

    val currentUser: Flow<UserEntity?> = userDao.getActiveUserFlow()

    suspend fun signUp(name: String, email: String, password: String): Result<UserEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase(Locale.ROOT)

        if (cleanName.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Name must be at least 2 characters"))
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a valid email address"))
        }
        if (password.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
        }

        val existing = userDao.getUserByEmail(cleanEmail)
        if (existing != null) {
            return@withContext Result.failure(IllegalArgumentException("An account with this email already exists"))
        }

        val salt = generateSalt()
        val passwordHash = hashPassword(password, salt)

        userDao.clearActiveSessions()

        val newUser = UserEntity(
            name = cleanName,
            email = cleanEmail,
            passwordHash = passwordHash,
            salt = salt,
            createdAt = System.currentTimeMillis(),
            isLoggedIn = true
        )
        val id = userDao.insertUser(newUser)
        Result.success(newUser.copy(id = id))
    }

    suspend fun signIn(email: String, password: String): Result<UserEntity> = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid email format"))
        }
        if (password.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Password cannot be empty"))
        }

        val user = userDao.getUserByEmail(cleanEmail)
            ?: return@withContext Result.failure(IllegalArgumentException("No account found with this email"))

        val computedHash = hashPassword(password, user.salt)
        if (computedHash != user.passwordHash) {
            return@withContext Result.failure(IllegalArgumentException("Incorrect password"))
        }

        userDao.clearActiveSessions()
        userDao.setActiveUser(user.id)
        Result.success(user.copy(isLoggedIn = true))
    }

    suspend fun signOut(): Unit = withContext(Dispatchers.IO) {
        userDao.clearActiveSessions()
    }

    suspend fun updateSettings(useMetricUnits: Boolean, ecoAlertsEnabled: Boolean): Unit = withContext(Dispatchers.IO) {
        val user = userDao.getActiveUser()
        if (user != null) {
            userDao.updateUser(
                user.copy(
                    useMetricUnits = useMetricUnits,
                    ecoAlertsEnabled = ecoAlertsEnabled
                )
            )
        }
    }

    private fun generateSalt(): String {
        val random = SecureRandom()
        val saltBytes = ByteArray(16)
        random.nextBytes(saltBytes)
        return saltBytes.joinToString("") { "%02x".format(it) }
    }

    private fun hashPassword(password: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt.toByteArray(Charsets.UTF_8))
        val digest = md.digest(password.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
