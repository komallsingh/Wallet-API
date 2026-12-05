
package org.example.repository

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.example.config.DatabaseFactory
import org.example.messaging.WalletEvent
import org.example.model.Wallet
import org.example.service.IdempotencyConflictException
import org.example.service.InsufficientFundsException
import org.example.service.WalletNotFoundException
import java.math.BigDecimal
import java.sql.Connection
import java.sql.ResultSet
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource
import java.security.MessageDigest

class ExposedWalletRepository(
    private val dataSource: DataSource
) : WalletRepository {

    // Compatibility constructor for older code that supplied Database.
    constructor(database: org.jetbrains.exposed.sql.Database) :
            this(DatabaseFactory.getDataSource())

    private fun <T> inTransaction(block: (Connection) -> T): T {
        dataSource.connection.use { connection ->
            connection.autoCommit = false

            try {
                val result = block(connection)
                connection.commit()
                return result
            } catch (exception: Exception) {
                connection.rollback()
                throw exception
            }
        }
    }

    override fun createWallet(
        ownerId: String,
        initialBalance: BigDecimal
    ): Wallet {
        require(ownerId.isNotBlank()) { "Owner ID cannot be empty" }
        require(initialBalance >= BigDecimal.ZERO) {
            "Initial balance cannot be negative"
        }

        return inTransaction { connection ->
            val id = UUID.randomUUID().toString()

            connection.prepareStatement(
                """
                INSERT INTO wallets (id, owner_id, balance)
                VALUES (?, ?, ?)
                """.trimIndent()
            ).use {
                it.setString(1, id)
                it.setString(2, ownerId)
                it.setBigDecimal(3, initialBalance)
                it.executeUpdate()
            }

            if (initialBalance > BigDecimal.ZERO) {
                insertLedger(
                    connection, id, initialBalance, "CREDIT"
                )
            }

            Wallet(id, ownerId, initialBalance)
        }
    }


    override fun getWallet(id: String): Wallet =
        dataSource.connection.use { connection ->
            val row = selectWallet(connection, id, false)
                ?: throw WalletNotFoundException()

            Wallet(
                id = id,
                ownerId = row.ownerId,
                balance = row.balance
            )
        }


    override fun credit(
        id: String,
        amount: BigDecimal
    ): Wallet = creditWithOutbox(
        id, amount, UUID.randomUUID().toString(), Instant.now().toString()
    )

    override fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet = debitWithOutbox(
        id, amount, UUID.randomUUID().toString(), Instant.now().toString()
    )

    override fun creditWithOutbox(
        id: String,
        amount: BigDecimal,
        eventId: String,
        occurredAt: String
    ): Wallet = inTransaction { connection ->
        requirePositive(amount, "CREDIT")

        val current = selectWallet(connection, id, true)
            ?: throw WalletNotFoundException()

        val updatedBalance = current.balance.add(amount)

        updateBalance(connection, id, updatedBalance)
        insertLedger(connection, id, amount, "CREDIT")
        insertOutbox(
            connection, id, amount, updatedBalance,
            "CREDIT", eventId, occurredAt
        )

        Wallet(id, current.ownerId, updatedBalance)
    }

    override fun debitWithOutbox(
        id: String,
        amount: BigDecimal,
        eventId: String,
        occurredAt: String
    ): Wallet = inTransaction { connection ->
        requirePositive(amount, "DEBIT")

        val current = selectWallet(connection, id, true)
            ?: throw WalletNotFoundException()

        if (current.balance < amount) {
            throw InsufficientFundsException()
        }

        val updatedBalance = current.balance.subtract(amount)

        updateBalance(connection, id, updatedBalance)
        insertLedger(connection, id, amount, "DEBIT")
        insertOutbox(
            connection, id, amount, updatedBalance,
            "DEBIT", eventId, occurredAt
        )

        Wallet(id, current.ownerId, updatedBalance)
    }

    override fun creditIdempotent(
        id: String,
        amount: BigDecimal,
        idempotencyKey: String,
        eventId: String,
        occurredAt: String
    ): Wallet = idempotentOperation(
        id, amount, idempotencyKey, eventId, occurredAt, "CREDIT"
    )

    override fun debitIdempotent(
        id: String,
        amount: BigDecimal,
        idempotencyKey: String,
        eventId: String,
        occurredAt: String
    ): Wallet = idempotentOperation(
        id, amount, idempotencyKey, eventId, occurredAt, "DEBIT"
    )

    private fun idempotentOperation(
        id: String,
        amount: BigDecimal,
        key: String,
        eventId: String,
        occurredAt: String,
        type: String
    ): Wallet = inTransaction { connection ->

        requirePositive(amount, type)
        require(key.isNotBlank()) { "Idempotency-Key is required" }
        require(key.length <= 255) { "Idempotency-Key is too long" }

        // Lock the wallet first. Concurrent requests using the same
        // wallet/key will serialize here.
        val current = selectWallet(connection, id, true)
            ?: throw WalletNotFoundException()

        val requestHash = hashRequest(type, amount)

        val previous = connection.prepareStatement(
            """
            SELECT request_hash, response_owner_id, response_balance
            FROM idempotency_records
            WHERE wallet_id = ? AND idempotency_key = ?
            """.trimIndent()
        ).use { statement ->
            statement.setString(1, id)
            statement.setString(2, key)

            statement.executeQuery().use { result ->
                if (result.next()) {
                    Triple(
                        result.getString("request_hash"),
                        result.getString("response_owner_id"),
                        result.getBigDecimal("response_balance")
                    )
                } else null
            }
        }

        if (previous != null) {
            if (previous.first != requestHash) {
                throw IdempotencyConflictException()
            }

            // Return the original response, not the current balance.
            return@inTransaction Wallet(
                id, previous.second, previous.third
            )
        }

        val updatedBalance = when (type) {
            "CREDIT" -> current.balance.add(amount)
            "DEBIT" -> {
                if (current.balance < amount) {
                    throw InsufficientFundsException()
                }
                current.balance.subtract(amount)
            }
            else -> error("Unsupported operation")
        }

        updateBalance(connection, id, updatedBalance)
        insertLedger(connection, id, amount, type)
        insertOutbox(
            connection, id, amount, updatedBalance,
            type, eventId, occurredAt
        )

        connection.prepareStatement(
            """
            INSERT INTO idempotency_records (
                wallet_id,
                idempotency_key,
                request_hash,
                response_owner_id,
                response_balance
            ) VALUES (?, ?, ?, ?, ?)
            """.trimIndent()
        ).use {
            it.setString(1, id)
            it.setString(2, key)
            it.setString(3, requestHash)
            it.setString(4, current.ownerId)
            it.setBigDecimal(5, updatedBalance)
            it.executeUpdate()
        }

        Wallet(id, current.ownerId, updatedBalance)
    }

    // Strategy 1: atomic conditional UPDATE.
    override fun debitAtomic(
        id: String,
        amount: BigDecimal
    ): Wallet = inTransaction { connection ->
        requirePositive(amount, "DEBIT")

        val result = connection.prepareStatement(
            """
            UPDATE wallets
            SET balance = balance - ?,
                version = version + 1
            WHERE id = ? AND balance >= ?
            RETURNING owner_id, balance
            """.trimIndent()
        ).use {
            it.setBigDecimal(1, amount)
            it.setString(2, id)
            it.setBigDecimal(3, amount)

            it.executeQuery().use { rs ->
                if (rs.next()) {
                    Wallet(
                        id,
                        rs.getString("owner_id"),
                        rs.getBigDecimal("balance")
                    )
                } else null
            }
        }

        if (result == null) {
            if (!walletExists(connection, id)) {
                throw WalletNotFoundException()
            }
            throw InsufficientFundsException()
        }

        insertLedger(connection, id, amount, "DEBIT")
        insertOutbox(
            connection, id, amount, result.balance,
            "DEBIT", UUID.randomUUID().toString(), Instant.now().toString()
        )

        result
    }

    // Strategy 2: pessimistic locking with SELECT FOR UPDATE.
    override fun debitPessimistic(
        id: String,
        amount: BigDecimal
    ): Wallet = debitWithOutbox(
        id,
        amount,
        UUID.randomUUID().toString(),
        Instant.now().toString()
    )

    // Strategy 3: optimistic locking using the version column.
    override fun debitOptimistic(
        id: String,
        amount: BigDecimal
    ): Wallet = inTransaction { connection ->
        requirePositive(amount, "DEBIT")

        var updatedWallet: Wallet? = null
        var attempts = 0
        val maxAttempts = 100

        while (updatedWallet == null && attempts < maxAttempts) {
            attempts++

            val current = selectWallet(connection, id, false)
                ?: throw WalletNotFoundException()

            if (current.balance < amount) {
                throw InsufficientFundsException()
            }

            val newBalance = current.balance.subtract(amount)

            val rowsUpdated = connection.prepareStatement(
                """
                UPDATE wallets
                SET balance = ?, version = version + 1
                WHERE id = ? AND version = ?
                """.trimIndent()
            ).use {
                it.setBigDecimal(1, newBalance)
                it.setString(2, id)
                it.setLong(3, current.version)
                it.executeUpdate()
            }

            if (rowsUpdated == 1) {
                updatedWallet = Wallet(
                    id, current.ownerId, newBalance
                )
            }
        }

        val result = updatedWallet
            ?: throw IllegalStateException(
                "Optimistic locking failed after $maxAttempts attempts"
            )

        insertLedger(connection, id, amount, "DEBIT")
        insertOutbox(
            connection, id, amount, result.balance,
            "DEBIT", UUID.randomUUID().toString(), Instant.now().toString()
        )

        result
    }

    private data class WalletRow(
        val ownerId: String,
        val balance: BigDecimal,
        val version: Long
    )

    private fun selectWallet(
        connection: Connection,
        id: String,
        forUpdate: Boolean
    ): WalletRow? {
        val sql = """
            SELECT owner_id, balance, version
            FROM wallets
            WHERE id = ?
            ${if (forUpdate) "FOR UPDATE" else ""}
        """.trimIndent()

        return connection.prepareStatement(sql).use {
            it.setString(1, id)

            it.executeQuery().use { rs ->
                if (rs.next()) {
                    WalletRow(
                        rs.getString("owner_id"),
                        rs.getBigDecimal("balance"),
                        rs.getLong("version")
                    )
                } else null
            }
        }
    }

    private fun updateBalance(
        connection: Connection,
        id: String,
        balance: BigDecimal
    ) {
        connection.prepareStatement(
            """
            UPDATE wallets
            SET balance = ?, version = version + 1
            WHERE id = ?
            """.trimIndent()
        ).use {
            it.setBigDecimal(1, balance)
            it.setString(2, id)
            check(it.executeUpdate() == 1)
        }
    }

    private fun insertLedger(
        connection: Connection,
        walletId: String,
        amount: BigDecimal,
        type: String
    ) {
        connection.prepareStatement(
            """
            INSERT INTO wallet_transactions (id, wallet_id, amount, type)
            VALUES (?, ?, ?, ?)
            """.trimIndent()
        ).use {
            it.setObject(1, UUID.randomUUID())
            it.setString(2, walletId)
            it.setBigDecimal(3, amount)
            it.setString(4, type)
            it.executeUpdate()
        }
    }

    private fun insertOutbox(
        connection: Connection,
        walletId: String,
        amount: BigDecimal,
        balance: BigDecimal,
        type: String,
        eventId: String,
        occurredAt: String
    ) {
        val event = WalletEvent(
            eventId = eventId,
            eventType = "WALLET_${type}ED",
            walletId = walletId,
            amount = amount.toPlainString(),
            balanceAfter = balance.toPlainString(),
            occurredAt = occurredAt
        )

        connection.prepareStatement(
            """
            INSERT INTO outbox_events (
                id, event_type, wallet_id, payload, status, attempts
            ) VALUES (?, ?, ?, ?, 'PENDING', 0)
            """.trimIndent()
        ).use {
            it.setString(1, eventId)
            it.setString(2, event.eventType)
            it.setString(3, walletId)
            it.setString(4, Json.encodeToString(event))
            it.executeUpdate()
        }
    }

    private fun walletExists(
        connection: Connection,
        id: String
    ): Boolean =
        connection.prepareStatement(
            "SELECT 1 FROM wallets WHERE id = ?"
        ).use {
            it.setString(1, id)
            it.executeQuery().use { rs -> rs.next() }
        }

    private fun hashRequest(
        type: String,
        amount: BigDecimal
    ): String {
        val canonical = "$type:${amount.stripTrailingZeros().toPlainString()}"
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))

        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun requirePositive(amount: BigDecimal, type: String) {
        require(amount > BigDecimal.ZERO) {
            "$type amount must be positive"
        }
    }
}
