package org.example.service

import org.example.cache.WalletCacheStore
import org.example.model.Wallet
import org.example.repository.WalletRepository
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class WalletService(
    private val repository: WalletRepository,
    private val cache: WalletCacheStore? = null
) {

    fun createWallet(
        ownerId: String,
        initialBalance: BigDecimal
    ): Wallet {
        return repository.createWallet(ownerId, initialBalance)
    }

    fun getWallet(id: String): Wallet {

        try {
            val cachedWallet = cache?.get(id)

            if (cachedWallet != null) {
                return cachedWallet
            }
        } catch (exception: Exception) {
            println("Redis read failed: ${exception.message}")
        }

        val wallet = repository.getWallet(id)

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

        val updatedWallet = repository.creditWithOutbox(
            id = id,
            amount = amount,
            eventId = UUID.randomUUID().toString(),
            occurredAt = Instant.now().toString()
        )

        evictCache(id)

        return updatedWallet
    }

    fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet {

        val updatedWallet = repository.debitWithOutbox(
            id = id,
            amount = amount,
            eventId = UUID.randomUUID().toString(),
            occurredAt = Instant.now().toString()
        )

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