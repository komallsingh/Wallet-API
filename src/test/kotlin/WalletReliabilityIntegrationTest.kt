
package org.example

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.serialization.json.Json
import org.example.messaging.WalletEvent
import org.example.model.Wallet
import org.example.repository.ExposedWalletRepository
import org.example.service.IdempotencyConflictException
import org.example.service.InsufficientFundsException
import org.flywaydb.core.Flyway
import java.math.BigDecimal
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.*

class WalletReliabilityIntegrationTest {

    private lateinit var dataSource: HikariDataSource
    private lateinit var repository: ExposedWalletRepository

    @BeforeTest
    fun setup() {
        val config = HikariConfig().apply {
            jdbcUrl = System.getenv("WALLET_TEST_JDBC_URL")
                ?: "jdbc:postgresql://localhost:5433/postgres"
            username = System.getenv("WALLET_TEST_DB_USER") ?: "postgres"
            password = System.getenv("WALLET_TEST_DB_PASSWORD") ?: "dev"
            driverClassName = "org.postgresql.Driver"
            maximumPoolSize = 60
            minimumIdle = 2
            connectionTimeout = 30000
        }

        dataSource = HikariDataSource(config)

        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .load()
            .migrate()

        repository = ExposedWalletRepository(dataSource)
    }

    @AfterTest
    fun tearDown() {
        if (::dataSource.isInitialized) {
            dataSource.close()
        }
    }

    private fun newWallet(balance: String = "100.00"): Wallet =
        repository.createWallet(
            ownerId = "test-${UUID.randomUUID()}",
            initialBalance = BigDecimal(balance)
        )

    private fun countRows(table: String, walletId: String): Int {
        require(table in listOf("wallet_transactions", "outbox_events"))

        dataSource.connection.use { connection ->
            connection.prepareStatement(
                "SELECT COUNT(*) FROM $table WHERE wallet_id = ?"
            ).use {
                it.setString(1, walletId)
                it.executeQuery().use { result ->
                    result.next()
                    return result.getInt(1)
                }
            }
        }
    }

    @Test
    fun `same idempotency key and same request credits only once`() {
        val wallet = newWallet()
        val key = UUID.randomUUID().toString()

        val first = repository.creditIdempotent(
            wallet.id,
            BigDecimal("10.00"),
            key,
            UUID.randomUUID().toString(),
            java.time.Instant.now().toString()
        )

        val second = repository.creditIdempotent(
            wallet.id,
            BigDecimal("10.00"),
            key,
            UUID.randomUUID().toString(),
            java.time.Instant.now().toString()
        )

        assertEquals(BigDecimal("110.00"), first.balance)
        assertEquals(first.balance, second.balance)
        assertEquals(2, countLedger(wallet.id, "CREDIT"))
        assertEquals(1, countOutbox(wallet.id))
    }

    @Test
    fun `same idempotency key with different amount returns conflict`() {
        val wallet = newWallet()
        val key = UUID.randomUUID().toString()

        repository.creditIdempotent(
            wallet.id,
            BigDecimal("10.00"),
            key,
            UUID.randomUUID().toString(),
            java.time.Instant.now().toString()
        )

        assertFailsWith<IdempotencyConflictException> {
            repository.creditIdempotent(
                wallet.id,
                BigDecimal("20.00"),
                key,
                UUID.randomUUID().toString(),
                java.time.Instant.now().toString()
            )
        }

        assertEquals(BigDecimal("110.00"), repository.getWallet(wallet.id).balance)
        assertEquals(2, countLedger(wallet.id, "CREDIT"))
        assertEquals(1, countOutbox(wallet.id))
    }

    @Test
    fun `twenty concurrent identical credits execute once`() {
        val wallet = newWallet()
        val key = UUID.randomUUID().toString()
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(20)

        try {
            val futures = (1..20).map {
                executor.submit<Wallet> {
                    start.await()
                    repository.creditIdempotent(
                        wallet.id,
                        BigDecimal("10.00"),
                        key,
                        UUID.randomUUID().toString(),
                        java.time.Instant.now().toString()
                    )
                }
            }

            start.countDown()

            val results = futures.map { it.get(30, TimeUnit.SECONDS) }

            assertEquals(20, results.size)
            assertTrue(results.all { it.balance == BigDecimal("110.00") })
            assertEquals(BigDecimal("110.00"), repository.getWallet(wallet.id).balance)
            assertEquals(2, countLedger(wallet.id, "CREDIT"))
            assertEquals(1, countOutbox(wallet.id))
        } finally {
            executor.shutdownNow()
        }
    }

    private fun verifyConcurrentDebits(
        strategy: (String, BigDecimal) -> Wallet
    ) {
        val wallet = newWallet("100.00")
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(50)

        try {
            val futures = (1..50).map {
                executor.submit<Boolean> {
                    start.await()

                    try {
                        strategy(wallet.id, BigDecimal("10.00"))
                        true
                    } catch (_: InsufficientFundsException) {
                        false
                    }
                }
            }

            start.countDown()

            val successes = futures.count {
                it.get(60, TimeUnit.SECONDS)
            }

            assertEquals(10, successes)
            assertEquals(
                BigDecimal("0.00"),
                repository.getWallet(wallet.id).balance
            )
            assertEquals(10, countLedger(wallet.id, "DEBIT"))
            assertEquals(10, countOutbox(wallet.id))
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `atomic update handles fifty concurrent debits`() {
        verifyConcurrentDebits(repository::debitAtomic)
    }

    @Test
    fun `pessimistic locking handles fifty concurrent debits`() {
        verifyConcurrentDebits(repository::debitPessimistic)
    }

    @Test
    fun `optimistic locking handles fifty concurrent debits`() {
        verifyConcurrentDebits(repository::debitOptimistic)
    }

    @Test
    fun `database rejects a negative wallet balance`() {
        val wallet = newWallet("100.00")

        assertFails {
            dataSource.connection.use { connection ->
                connection.prepareStatement(
                    "UPDATE wallets SET balance = -1 WHERE id = ?"
                ).use {
                    it.setString(1, wallet.id)
                    it.executeUpdate()
                }
            }
        }

        assertEquals(
            BigDecimal("100.00"),
            repository.getWallet(wallet.id).balance
        )
    }

    @Test
    fun `processed event ID can only be inserted once`() {
        val eventId = UUID.randomUUID().toString()

        fun insertEvent(): Int =
            dataSource.connection.use { connection ->
                connection.prepareStatement(
                    """
                    INSERT INTO processed_events(event_id)
                    VALUES (?)
                    ON CONFLICT (event_id) DO NOTHING
                    """.trimIndent()
                ).use {
                    it.setString(1, eventId)
                    it.executeUpdate()
                }
            }

        assertEquals(1, insertEvent())
        assertEquals(0, insertEvent())
    }
    private fun countLedger(walletId: String, type: String): Int {
        dataSource.connection.use { connection ->
            connection.prepareStatement(
                """
            SELECT COUNT(*) FROM wallet_transactions
            WHERE wallet_id = ? AND type = ?
            """.trimIndent()
            ).use {
                it.setString(1, walletId)
                it.setString(2, type)
                it.executeQuery().use { result ->
                    result.next()
                    return result.getInt(1)
                }
            }
        }
    }

    private fun countOutbox(walletId: String): Int {
        dataSource.connection.use { connection ->
            connection.prepareStatement(
                "SELECT COUNT(*) FROM outbox_events WHERE wallet_id = ?"
            ).use {
                it.setString(1, walletId)
                it.executeQuery().use { result ->
                    result.next()
                    return result.getInt(1)
                }
            }
        }
    }
}
