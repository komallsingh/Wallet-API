package org.example.cache

import org.example.model.Wallet

interface WalletCacheStore {
    fun get(id: String): Wallet?
    fun put(wallet: Wallet)
    fun evict(id: String)
}