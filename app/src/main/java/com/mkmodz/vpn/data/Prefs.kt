package com.mkmodz.vpn.data

import android.content.Context
import com.mkmodz.vpn.vpn.SecureStore
import com.wireguard.crypto.Key
import com.wireguard.crypto.KeyPair

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("mkmodz", Context.MODE_PRIVATE)

    var autoConnect: Boolean
        get() = sp.getBoolean("autoConnect", false)
        set(v) = sp.edit().putBoolean("autoConnect", v).apply()
    var autoReconnect: Boolean
        get() = sp.getBoolean("autoReconnect", true)
        set(v) = sp.edit().putBoolean("autoReconnect", v).apply()
    var notifications: Boolean
        get() = sp.getBoolean("notifications", true)
        set(v) = sp.edit().putBoolean("notifications", v).apply()
    var dnsOverride: String
        get() = sp.getString("dns", "") ?: ""
        set(v) = sp.edit().putString("dns", v.trim()).apply()
    var backendUrl: String
        get() = sp.getString("backendUrl", "") ?: ""
        set(v) = sp.edit().putString("backendUrl", v.trim()).apply()
    var lastServerId: String?
        get() = sp.getString("lastServer", null)
        set(v) = sp.edit().putString("lastServer", v).apply()

    var accessCode: String
        get() = sp.getString("accessCode", null)?.let { SecureStore.decrypt(it) } ?: ""
        set(v) = sp.edit().putString("accessCode", if (v.isBlank()) null else SecureStore.encrypt(v.trim())).apply()

    var favorites: Set<String>
        get() = sp.getStringSet("favorites", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("favorites", v).apply()

    var recents: List<String>
        get() = (sp.getString("recents", "") ?: "").split(",").filter { it.isNotBlank() }
        set(v) = sp.edit().putString("recents", v.joinToString(",")).apply()

    /** Servers last fetched from the admin backend (public data only). */
    var cachedServers: List<Server>
        get() = runCatching { Server.listFromJson(sp.getString("servers", "[]") ?: "[]", "own") }.getOrDefault(emptyList())
        set(v) = sp.edit().putString("servers", Server.listToJson(v)).apply()

    /** Provider-imported servers; the JSON contains provider keys, so it is stored encrypted. */
    var importedServers: List<Server>
        get() = runCatching {
            val plain = sp.getString("imported", null)?.let { SecureStore.decrypt(it) } ?: "[]"
            Server.listFromJson(plain, "provider")
        }.getOrDefault(emptyList())
        set(v) = sp.edit().putString("imported", SecureStore.encrypt(Server.listToJson(v))).apply()

    /** Device WireGuard private key, generated on-device and kept encrypted. Never leaves the phone. */
    fun privateKey(): String {
        sp.getString("wgPriv", null)?.let { SecureStore.decrypt(it) }?.let { return it }
        val fresh = KeyPair().privateKey.toBase64()
        sp.edit().putString("wgPriv", SecureStore.encrypt(fresh)).apply()
        return fresh
    }

    fun devicePublicKey(): String = KeyPair(Key.fromBase64(privateKey())).publicKey.toBase64()
}
