package com.quickmerge.app.data

import android.content.Context
import com.quickmerge.app.data.api.BitbucketApi
import com.quickmerge.app.data.api.CloudApi
import com.quickmerge.app.data.api.ConnectionOptions
import com.quickmerge.app.data.api.DataCenterApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Session(val account: Account, val api: BitbucketApi, val user: User?)

class SessionManager(private val context: Context, private val settings: SettingsStore) {

    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _restored = MutableStateFlow(false)
    val restored: StateFlow<Boolean> = _restored.asStateFlow()

    val api: BitbucketApi get() = _session.value?.api ?: error("Oturum açılmamış")

    suspend fun restore() {
        if (_restored.value) return
        settings.loadAccount()?.let { account ->
            _session.value = Session(account, createApi(account), null)
        }
        _restored.value = true
    }

    suspend fun login(account: Account): Result<User> = runCatching {
        val api = createApi(account)
        val user = api.currentUser()
        settings.saveAccount(account)
        _session.value = Session(account, api, user)
        user
    }

    suspend fun reconnect() {
        val current = _session.value ?: return
        _session.value = Session(current.account, createApi(current.account), null)
    }

    suspend fun currentUser(): User? {
        val current = _session.value ?: return null
        current.user?.let { return it }
        return runCatching { current.api.currentUser() }.getOrNull()?.also { user ->
            _session.value = _session.value?.copy(user = user)
        }
    }

    @androidx.annotation.VisibleForTesting
    fun attach(session: Session) {
        _session.value = session
        _restored.value = true
    }

    suspend fun logout() {
        settings.clearAccount()
        _session.value = null
    }

    suspend fun connectionOptions() = ConnectionOptions(
        extraHeaders = settings.loadZtnaHeaders(),
        clientCertAlias = settings.current().clientCertAlias,
        context = context.applicationContext,
    )

    suspend fun createApi(account: Account): BitbucketApi {
        val options = connectionOptions()
        return when (account.type) {
            ServerType.CLOUD -> CloudApi(account, options)
            ServerType.DATA_CENTER -> DataCenterApi(account, options)
        }
    }
}
