package com.anytypeio.anytype.device

import com.anytypeio.anytype.domain.base.AppCoroutineDispatchers
import com.anytypeio.anytype.domain.base.fold
import com.anytypeio.anytype.domain.device.DeviceTokenStoringService
import com.anytypeio.anytype.domain.notifications.RegisterDeviceToken
import com.google.firebase.messaging.FirebaseMessaging
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber

class DeviceTokenStoringServiceImpl @Inject constructor(
    private val registerDeviceToken: RegisterDeviceToken,
    private val dispatchers: AppCoroutineDispatchers,
    private val scope: CoroutineScope
) : DeviceTokenStoringService {

    override fun saveToken(token: String) {
        proceedWithUpdatingToken(token = token)
    }

    override fun start() {
        scope.launch(dispatchers.io) {
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    if (token.isNotEmpty()) {
                        proceedWithUpdatingToken(token = token)
                    } else {
                        Timber.w("Firebase token is empty")
                    }
                }
                .addOnFailureListener {
                    Timber.w("Failed to get Firebase token")
                }
        }
    }

    private fun proceedWithUpdatingToken(token: String?) {
        if (!token.isNullOrEmpty()) {
            scope.launch(dispatchers.io) {
                val params = RegisterDeviceToken.Params(token = token)
                registerDeviceToken.async(params).fold(
                    onSuccess = {
                        Timber.d("Submitted FCM token to the registration service")
                    },
                    onFailure = {
                        Timber.w("Failed to submit FCM token to the registration service")
                    }
                )
            }
        }
    }

    override fun stop() {
        // Nothing to do here
    }
    
    override suspend fun getToken(): String? {
        return try {
            FirebaseMessaging.getInstance().token.await()
        } catch (_: Exception) {
            Timber.w("Failed to get Firebase token")
            null
        }
    }
}
