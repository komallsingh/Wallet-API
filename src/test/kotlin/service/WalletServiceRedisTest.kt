package service

import org.example.cache.WalletCacheStore
import org.example.model.Wallet
import org.example.repository.WalletRepository
import org.example.service.WalletService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class WalletServiceRedisTest {

    private val walletId = "wallet-101"

    private val initialWallet = Wallet(
        id = walletId,
        ownerId = "user-101",
        balance = BigDecimal("500.00")
    )

    private class FakeRepository(
        private val wallet: Wallet
    ) : WalletRepository {

        var getCalls = 0
        var creditCalls = 0
        var debitCalls = 0

        private var currentWallet = wallet

        override fun createWallet(
            ownerId: String,
            initialBalance: BigDecimal
        ): Wallet {
            return Wallet("new-wallet", ownerId, initialBalance)
        }

        override fun getWallet(id: String): Wallet {
            getCalls++
            return currentWallet
        }

        override fun credit(
            id: String,
            amount: BigDecimal
        ): Wallet {
            creditCalls++

            currentWallet = currentWallet.copy(
                balance = currentWallet.balance.add(amount)
            )

            return currentWallet
        }

        override fun debit(
            id: String,
            amount: BigDecimal
        ): Wallet {
            debitCalls++

            currentWallet = currentWallet.copy(
                balance = currentWallet.balance.subtract(amount)
            )

            return currentWallet
        }
    }

    private class FakeCache : WalletCacheStore {

        private val wallets = mutableMapOf<String, Wallet>()

        var getCalls = 0
        var putCalls = 0
        var evictCalls = 0

        override fun get(id: String): Wallet? {
            getCalls++
            return wallets[id]
        }

        override fun put(wallet: Wallet) {
            putCalls++
            wallets[wallet.id] = wallet
        }

        override fun evict(id: String) {
            evictCalls++
            wallets.remove(id)
        }
    }

    @Test
    fun `cache hit should avoid database call`() {

        val repository = FakeRepository(initialWallet)
        val cache = FakeCache()

        cache.put(initialWallet)

        val service = WalletService(repository, cache)

        val result = service.getWallet(walletId)

        assertEquals(initialWallet, result)
        assertEquals(0, repository.getCalls)
    }

    @Test
    fun `cache miss should fetch from database and populate cache`() {

        val repository = FakeRepository(initialWallet)
        val cache = FakeCache()

        val service = WalletService(repository, cache)

        val result = service.getWallet(walletId)

        assertEquals(initialWallet, result)
        assertEquals(1, repository.getCalls)
        assertEquals(1, cache.putCalls)
        assertEquals(initialWallet, cache.get(walletId))
    }

    @Test
    fun `credit should invalidate wallet cache`() {

        val repository = FakeRepository(initialWallet)
        val cache = FakeCache()

        cache.put(initialWallet)

        val service = WalletService(repository, cache)

        val result = service.credit(
            walletId,
            BigDecimal("200.00")
        )

        assertEquals(BigDecimal("700.00"), result.balance)
        assertEquals(1, repository.creditCalls)
        assertEquals(1, cache.evictCalls)
        assertNull(cache.get(walletId))
    }

    @Test
    fun `debit should invalidate wallet cache`() {

        val repository = FakeRepository(initialWallet)
        val cache = FakeCache()

        cache.put(initialWallet)

        val service = WalletService(repository, cache)

        val result = service.debit(
            walletId,
            BigDecimal("100.00")
        )

        assertEquals(BigDecimal("400.00"), result.balance)
        assertEquals(1, repository.debitCalls)
        assertEquals(1, cache.evictCalls)
        assertNull(cache.get(walletId))
    }
}