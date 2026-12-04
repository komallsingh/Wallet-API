package service

import org.example.messaging.WalletEvent
import org.example.messaging.WalletEventPublisher
import org.example.model.Wallet
import org.example.repository.WalletRepository
import org.example.service.WalletService
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WalletServiceKafkaTest {

    private val initialWallet = Wallet(
        id = "wallet-101",
        ownerId = "user-101",
        balance = BigDecimal("500.00")
    )

    private class FakeRepository(
        private val initialWallet: Wallet
    ) : WalletRepository {

        var failCredit = false
        var failDebit = false

        override fun createWallet(
            ownerId: String,
            initialBalance: BigDecimal
        ): Wallet {
            return Wallet(
                "wallet-new",
                ownerId,
                initialBalance
            )
        }

        override fun getWallet(id: String): Wallet {
            return initialWallet
        }

        override fun credit(
            id: String,
            amount: BigDecimal
        ): Wallet {

            if (failCredit) {
                throw IllegalArgumentException("Credit failed")
            }

            return initialWallet.copy(
                balance = initialWallet.balance.add(amount)
            )
        }

        override fun debit(
            id: String,
            amount: BigDecimal
        ): Wallet {

            if (failDebit) {
                throw IllegalArgumentException("Debit failed")
            }

            return initialWallet.copy(
                balance = initialWallet.balance.subtract(amount)
            )
        }
    }

    private class FakePublisher : WalletEventPublisher {

        var publishedEvent: WalletEvent? = null
        var shouldFail = false

        override fun publish(event: WalletEvent) {

            if (shouldFail) {
                throw RuntimeException("Kafka unavailable")
            }

            publishedEvent = event
        }
    }

    @Test
    fun `credit should publish wallet credited event`() {

        val repository = FakeRepository(initialWallet)
        val publisher = FakePublisher()

        val service = WalletService(
            repository = repository,
            eventPublisher = publisher
        )

        val result = service.credit(
            "wallet-101",
            BigDecimal("200.00")
        )

        assertEquals(BigDecimal("700.00"), result.balance)

        val event = publisher.publishedEvent

        assertNotNull(event)
        assertEquals("WALLET_CREDITED", event.eventType)
        assertEquals("wallet-101", event.walletId)
        assertEquals("200.00", event.amount)
        assertEquals("700.00", event.balanceAfter)
    }

    @Test
    fun `debit should publish wallet debited event`() {

        val repository = FakeRepository(initialWallet)
        val publisher = FakePublisher()

        val service = WalletService(
            repository = repository,
            eventPublisher = publisher
        )

        val result = service.debit(
            "wallet-101",
            BigDecimal("100.00")
        )

        assertEquals(BigDecimal("400.00"), result.balance)

        val event = publisher.publishedEvent

        assertNotNull(event)
        assertEquals("WALLET_DEBITED", event.eventType)
        assertEquals("100.00", event.amount)
        assertEquals("400.00", event.balanceAfter)
    }

    @Test
    fun `failed database credit should not publish event`() {

        val repository = FakeRepository(initialWallet)
        repository.failCredit = true

        val publisher = FakePublisher()

        val service = WalletService(
            repository = repository,
            eventPublisher = publisher
        )

        assertFailsWith<IllegalArgumentException> {
            service.credit(
                "wallet-101",
                BigDecimal("200.00")
            )
        }

        assertNull(publisher.publishedEvent)
    }

    @Test
    fun `Kafka failure should not fail successful credit`() {

        val repository = FakeRepository(initialWallet)
        val publisher = FakePublisher()
        publisher.shouldFail = true

        val service = WalletService(
            repository = repository,
            eventPublisher = publisher
        )

        val result = service.credit(
            "wallet-101",
            BigDecimal("200.00")
        )

        assertEquals(BigDecimal("700.00"), result.balance)
    }
}