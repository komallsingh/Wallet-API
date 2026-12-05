package org.example.repository

import kotlinx.serialization.json.Json
import org.example.messaging.WalletEvent
import org.example.model.Wallet
import org.example.service.InsufficientFundsException
import org.example.service.WalletNotFoundException
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.*

class ExposedWalletRepository(
    private val database: Database
) : WalletRepository {

    override fun createWallet(
        ownerId: String,
        initialBalance: BigDecimal
    ): Wallet = transaction(database) {

        require(ownerId.isNotBlank()) {
            "Owner ID cannot be empty"
        }

        require(initialBalance >= BigDecimal.ZERO) {
            "Initial balance cannot be negative"
        }

        val id = UUID.randomUUID().toString()

        Wallets.insert {
            it[Wallets.id] = id
            it[Wallets.ownerId] = ownerId
            it[Wallets.balance] = initialBalance
        }

        if (initialBalance > BigDecimal.ZERO) {
            WalletTransactions.insert {
                it[walletId] = id
                it[amount] = initialBalance
                it[type] = "CREDIT"
            }
        }

        Wallet(
            id = id,
            ownerId = ownerId,
            balance = initialBalance
        )
    }

    override fun getWallet(id: String): Wallet =
        transaction(database) {

            val row = Wallets
                .selectAll()
                .where { Wallets.id eq id }
                .singleOrNull()
                ?: throw WalletNotFoundException()

            rowToWallet(row)
        }

    // Existing method retained for compatibility.
    override fun credit(
        id: String,
        amount: BigDecimal
    ): Wallet = updateWallet(
        id = id,
        amount = amount,
        type = "CREDIT"
    )

    // Existing method retained for compatibility.
    override fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet = updateWallet(
        id = id,
        amount = amount,
        type = "DEBIT"
    )

    override fun creditWithOutbox(
        id: String,
        amount: BigDecimal,
        eventId: String,
        occurredAt: String
    ): Wallet = updateWallet(
        id = id,
        amount = amount,
        type = "CREDIT",
        eventId = eventId,
        occurredAt = occurredAt
    )

    override fun debitWithOutbox(
        id: String,
        amount: BigDecimal,
        eventId: String,
        occurredAt: String
    ): Wallet = updateWallet(
        id = id,
        amount = amount,
        type = "DEBIT",
        eventId = eventId,
        occurredAt = occurredAt
    )

    private fun updateWallet(
        id: String,
        amount: BigDecimal,
        type: String,
        eventId: String? = null,
        occurredAt: String? = null
    ): Wallet = transaction(database) {

        require(amount > BigDecimal.ZERO) {
            "$type amount must be positive"
        }

        val row = Wallets
            .selectAll()
            .where { Wallets.id eq id }
            .forUpdate()
            .singleOrNull()
            ?: throw WalletNotFoundException()

        val currentBalance = row[Wallets.balance]

        val updatedBalance = when (type) {
            "CREDIT" -> currentBalance.add(amount)

            "DEBIT" -> {
                if (currentBalance < amount) {
                    throw InsufficientFundsException()
                }

                currentBalance.subtract(amount)
            }

            else -> error("Unsupported transaction type")
        }

        Wallets.update({ Wallets.id eq id }) {
            it[Wallets.balance] = updatedBalance
        }

        WalletTransactions.insert {
            it[walletId] = id
            it[WalletTransactions.amount] = amount
            it[WalletTransactions.type] = type
        }

        val wallet = Wallet(
            id = id,
            ownerId = row[Wallets.ownerId],
            balance = updatedBalance
        )

        // This insert is in the SAME PostgreSQL transaction.
        if (eventId != null && occurredAt != null) {

            val event = WalletEvent(
                eventId = eventId,
                eventType = "WALLET_${type}ED",
                walletId = wallet.id,
                amount = amount.toPlainString(),
                balanceAfter = updatedBalance.toPlainString(),
                occurredAt = occurredAt
            )

            OutboxEvents.insert {
                it[OutboxEvents.id] = event.eventId
                it[OutboxEvents.eventType] = event.eventType
                it[OutboxEvents.walletId] = event.walletId
                it[OutboxEvents.payload] =
                    Json.encodeToString(event)

                it[OutboxEvents.status] = "PENDING"
                it[OutboxEvents.attempts] = 0
                it[OutboxEvents.nextAttemptAt] =
                    OffsetDateTime.now()

                it[OutboxEvents.createdAt] =
                    OffsetDateTime.now()
            }
        }

        wallet
    }

    private fun rowToWallet(row: ResultRow): Wallet {
        return Wallet(
            id = row[Wallets.id],
            ownerId = row[Wallets.ownerId],
            balance = row[Wallets.balance]
        )
    }
}