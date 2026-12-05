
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
    ): Wallet = repository.createWallet(ownerId, initialBalance)

    fun getWallet(id: String): Wallet {
        try {
            val cached = cache?.get(id)
            if (cached != null) return cached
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

    // Compatibility methods for internal callers.
    fun credit(id: String, amount: BigDecimal): Wallet =
        repository.creditWithOutbox(
            id, amount, UUID.randomUUID().toString(), Instant.now().toString()
        ).also { evictCache(id) }

    fun debit(id: String, amount: BigDecimal): Wallet =
        repository.debitWithOutbox(
            id, amount, UUID.randomUUID().toString(), Instant.now().toString()
        ).also { evictCache(id) }

    // Idempotent API methods.
    fun credit(
        id: String,
        amount: BigDecimal,
        idempotencyKey: String
    ): Wallet = repository.creditIdempotent(
        id,
        amount,
        idempotencyKey,
        UUID.randomUUID().toString(),
        Instant.now().toString()
    ).also { evictCache(id) }

    fun debit(
        id: String,
        amount: BigDecimal,
        idempotencyKey: String
    ): Wallet = repository.debitIdempotent(
        id,
        amount,
        idempotencyKey,
        UUID.randomUUID().toString(),
        Instant.now().toString()
    ).also { evictCache(id) }

    fun debitAtomic(id: String, amount: BigDecimal): Wallet =
        repository.debitAtomic(id, amount).also { evictCache(id) }

    fun debitPessimistic(id: String, amount: BigDecimal): Wallet =
        repository.debitPessimistic(id, amount).also { evictCache(id) }

    fun debitOptimistic(id: String, amount: BigDecimal): Wallet =
        repository.debitOptimistic(id, amount).also { evictCache(id) }

    private fun evictCache(id: String) {
        try {
            cache?.evict(id)
        } catch (exception: Exception) {
            println("Redis cache invalidation failed: ${exception.message}")
        }
    }
}
