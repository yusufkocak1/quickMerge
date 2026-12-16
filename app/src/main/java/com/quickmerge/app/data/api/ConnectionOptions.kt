package com.quickmerge.app.data.api

import android.content.Context
import android.security.KeyChain
import okhttp3.OkHttpClient
import java.net.Socket
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager

data class ConnectionOptions(
    val extraHeaders: Map<String, String> = emptyMap(),
    val clientCertAlias: String? = null,
    val context: Context? = null,
)

fun OkHttpClient.Builder.applyClientCertificate(options: ConnectionOptions): OkHttpClient.Builder {
    val alias = options.clientCertAlias ?: return this
    val context = options.context ?: return this
    val keyManager = KeyChainKeyManager(context.applicationContext, alias)
    val trustFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    trustFactory.init(null as KeyStore?)
    val trustManager = trustFactory.trustManagers.filterIsInstance<X509TrustManager>().first()
    val sslContext = SSLContext.getInstance("TLS")
    sslContext.init(arrayOf(keyManager), arrayOf(trustManager), null)
    return sslSocketFactory(sslContext.socketFactory, trustManager)
}

private class KeyChainKeyManager(private val context: Context, private val alias: String) : X509KeyManager {
    override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = alias
    override fun getCertificateChain(alias: String?): Array<X509Certificate>? = KeyChain.getCertificateChain(context, this.alias)
    override fun getPrivateKey(alias: String?): PrivateKey? = KeyChain.getPrivateKey(context, this.alias)
    override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(alias)
    override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
    override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
}
