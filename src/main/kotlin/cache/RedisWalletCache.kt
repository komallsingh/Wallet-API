package org.example.cache

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.example.config.RedisFactory
import org.example.model.Wallet

class RedisWalletCache : WalletCacheStore {

    private val json = Json

    companion object {
        private const val TTL_SECONDS = 300L
        private const val KEY_PREFIX = "wallet:"
    }

    override fun get(id: String): Wallet? {
        val cachedValue = RedisFactory.get(KEY_PREFIX + id)
            ?: return null

        return json.decodeFromString<WalletCache>(cachedValue)
            .toWallet()
    }

    override fun put(wallet: Wallet) {
        val cacheData = WalletCache.fromWallet(wallet)
        val serialized = json.encodeToString(cacheData)

        RedisFactory.set(
            KEY_PREFIX + wallet.id,
            serialized,
            TTL_SECONDS
        )
    }

    override fun evict(id: String) {
        RedisFactory.delete(KEY_PREFIX + id)
    }
}