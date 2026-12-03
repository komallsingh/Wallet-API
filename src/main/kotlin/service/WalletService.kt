package org.example.service

import org.example.cache.WalletCacheStore
import org.example.model.Wallet
import org.example.repository.WalletRepository
import java.math.BigDecimal

class WalletService(
    private val repository: WalletRepository,
    private val cache: WalletCacheStore? = null
) {

    fun createWallet(
        ownerId: String,
        initialBalance: BigDecimal
    ): Wallet {

        return repository.createWallet(
            ownerId,
            initialBalance
        )
    }

    fun getWallet(id: String): Wallet {

        // 1. Try Redis first
        try {
            val cachedWallet = cache?.get(id)

            if (cachedWallet != null) {
                return cachedWallet
            }
        } catch (exception: Exception) {
            println("Redis read failed: ${exception.message}")
        }

        // 2. Cache miss or Redis failure: fetch from PostgreSQL
        val wallet = repository.getWallet(id)

        // 3. Populate Redis for the next request
        try {
            cache?.put(wallet)
        } catch (exception: Exception) {
            println("Redis cache write failed: ${exception.message}")
        }

        return wallet
    }

    fun credit(
        id: String,
        amount: BigDecimal
    ): Wallet {

        // PostgreSQL transaction completes first
        val updatedWallet = repository.credit(id, amount)

        // Invalidate cache only after successful repository operation
        evictCache(id)

        return updatedWallet
    }

    fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet {

        val updatedWallet = repository.debit(id, amount)

        evictCache(id)

        return updatedWallet
    }
    private fun evictCache(id: String) {
        try {
            cache?.evict(id)
        } catch (exception: Exception) {
            println("Redis cache invalidation failed: ${exception.message}")
        }
    }
}