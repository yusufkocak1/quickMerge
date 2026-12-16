package com.quickmerge.app.vpn

import android.content.Context
import android.content.Intent

enum class AccessKind { VPN, ZTNA }

data class SecureAccessApp(val packageName: String, val label: String, val kind: AccessKind)

object SecureAccessApps {

    val known = listOf(
        SecureAccessApp("com.zscaler.zscaler", "Zscaler Client Connector", AccessKind.ZTNA),
        SecureAccessApp("com.cloudflare.cloudflareoneagent", "Cloudflare One Agent", AccessKind.ZTNA),
        SecureAccessApp("com.cloudflare.onedotonedotonedotone", "Cloudflare WARP", AccessKind.ZTNA),
        SecureAccessApp("com.netskope.netskopeclient", "Netskope Client", AccessKind.ZTNA),
        SecureAccessApp("com.twingate", "Twingate", AccessKind.ZTNA),
        SecureAccessApp("com.tailscale.ipn", "Tailscale", AccessKind.ZTNA),
        SecureAccessApp("com.microsoft.scmx", "Microsoft Defender (Global Secure Access)", AccessKind.ZTNA),
        SecureAccessApp("com.fortinet.forticlient", "FortiClient (ZTNA)", AccessKind.ZTNA),
        SecureAccessApp("com.paloaltonetworks.globalprotect", "GlobalProtect / Prisma Access", AccessKind.ZTNA),
        SecureAccessApp("com.cisco.anyconnect.vpn.android.avf", "Cisco Secure Client", AccessKind.VPN),
        SecureAccessApp("com.fortinet.forticlient_vpn", "FortiClient VPN", AccessKind.VPN),
        SecureAccessApp("net.openvpn.openvpn", "OpenVPN Connect", AccessKind.VPN),
        SecureAccessApp("de.blinkt.openvpn", "OpenVPN for Android", AccessKind.VPN),
        SecureAccessApp("com.wireguard.android", "WireGuard", AccessKind.VPN),
        SecureAccessApp("com.checkpoint.VPN", "Check Point Capsule VPN", AccessKind.VPN),
        SecureAccessApp("net.pulsesecure.pulsesecure", "Ivanti Secure Access", AccessKind.VPN),
        SecureAccessApp("com.f5.edge.client_ics", "F5 Access", AccessKind.VPN),
        SecureAccessApp("com.sonicwall.mobileconnect", "SonicWall Mobile Connect", AccessKind.VPN),
    )

    fun installed(context: Context): List<SecureAccessApp> =
        known.filter { context.packageManager.getLaunchIntentForPackage(it.packageName) != null }

    fun launchIntent(context: Context, app: SecureAccessApp): Intent? =
        context.packageManager.getLaunchIntentForPackage(app.packageName)
}
