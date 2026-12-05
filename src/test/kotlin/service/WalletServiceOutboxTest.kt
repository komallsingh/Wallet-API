package service

import org.example.model.Wallet
import org.example.repository.WalletRepository
import org.example.service.WalletService
import org.example.cache.WalletCacheStore
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WalletServiceOutboxTest {

    private val walletId = "wallet-123"

    private val wallet = Wallet(
        id = walletId,
        ownerId = "user-123",
        balance = BigDecimal("1500.00")
    )

    private class FakeWalletRepository : WalletRepository {

        var creditCalled = false
        var debitCalled = false

        var receivedEventId: String? = null
        var receivedOccurredAt: String? = null

        override fun createWallet(
            ownerId: String,
            initialBalance: BigDecimal
        ): Wallet = throw UnsupportedOperationException()

        override fun getWallet(id: String): Wallet =
            throw UnsupportedOperationException()

        override fun credit(id: String, amount: BigDecimal): Wallet =
            throw UnsupportedOperationException()

        override fun debit(id: String, amount: BigDecimal): Wallet =
            throw UnsupportedOperationException()

        override fun creditWithOutbox(
            id: String,
            amount: BigDecimal,
            eventId: String,
            occurredAt: String
        ): Wallet {
            creditCalled = true
            receivedEventId = eventId
            receivedOccurredAt = occurredAt
            return Wallet(id, "user-123", BigDecimal("1500.00"))
        }

        override fun debitWithOutbox(
            id: String,
            amount: BigDecimal,
            eventId: String,
            occurredAt: String
        ): Wallet {
            debitCalled = true
            receivedEventId = eventId
            receivedOccurredAt = occurredAt
            return Wallet(id, "user-123", BigDecimal("1500.00"))
        }
    }

    private class FakeWalletCache : WalletCacheStore {
        var evictedWalletId: String? = null

        override fun get(id: String): Wallet? = null

        override fun put(wallet: Wallet) {}

        override fun evict(id: String) {
            evictedWalletId = id
        }
    }

    @Test
    fun `credit should use repository outbox method`() {
        val repository = FakeWalletRepository()
        val cache = FakeWalletCache()
        val service = WalletService(repository, cache)

        service.credit(walletId, BigDecimal("500.00"))

        assertTrue(repository.creditCalled)
        assertNotNull(repository.receivedEventId)
        assertTrue(
            runCatching {
                UUID.fromString(repository.receivedEventId)
            }.isSuccess
        )

        assertNotNull(repository.receivedOccurredAt)
        assertTrue(
            runCatching {
                Instant.parse(repository.receivedOccurredAt)
            }.isSuccess
        )

        assertEquals(walletId, cache.evictedWalletId)
    }

    @Test
    fun `debit should use repository outbox method`() {
        val repository = FakeWalletRepository()
        val cache = FakeWalletCache()
        val service = WalletService(repository, cache)

        service.debit(walletId, BigDecimal("200.00"))

        assertTrue(repository.debitCalled)
        assertNotNull(repository.receivedEventId)
        assertNotNull(repository.receivedOccurredAt)
        assertEquals(walletId, cache.evictedWalletId)
    }
}