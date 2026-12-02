package org.example.repository

import org.example.model.Wallet
import org.example.service.InsufficientFundsException
import org.example.service.WalletNotFoundException
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.math.BigDecimal
import java.util.UUID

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

        // Record the initial funding if there is any
        if (initialBalance > BigDecimal.ZERO) {
            WalletTransactions.insert {
                it[WalletTransactions.walletId] = id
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

    override fun credit(
        id: String,
        amount: BigDecimal
    ): Wallet = transaction(database) {

        require(amount > BigDecimal.ZERO) {
            "Credit amount must be positive"
        }

        // Lock the wallet row while updating it
        val row = Wallets
            .selectAll()
            .where { Wallets.id eq id }
            .forUpdate()
            .singleOrNull()
            ?: throw WalletNotFoundException()

        val currentBalance = row[Wallets.balance]

        val updatedBalance = currentBalance.add(amount)

        Wallets.update({ Wallets.id eq id }) {
            it[Wallets.balance] = updatedBalance
        }

        WalletTransactions.insert {
            it[WalletTransactions.walletId] = id
            it[WalletTransactions.amount] = amount
            it[WalletTransactions.type] = "CREDIT"
        }

        Wallet(
            id = id,
            ownerId = row[Wallets.ownerId],
            balance = updatedBalance
        )
    }

    override fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet = transaction(database) {

        require(amount > BigDecimal.ZERO) {
            "Debit amount must be positive"
        }

        val row = Wallets
            .selectAll()
            .where { Wallets.id eq id }
            .forUpdate()
            .singleOrNull()
            ?: throw WalletNotFoundException()

        val currentBalance = row[Wallets.balance]

        if (currentBalance < amount) {
            throw InsufficientFundsException()
        }

        val updatedBalance = currentBalance.subtract(amount)

        Wallets.update({ Wallets.id eq id }) {
            it[Wallets.balance] = updatedBalance
        }

        WalletTransactions.insert {
            it[WalletTransactions.walletId] = id
            it[WalletTransactions.amount] = amount
            it[WalletTransactions.type] = "DEBIT"
        }

        Wallet(
            id = id,
            ownerId = row[Wallets.ownerId],
            balance = updatedBalance
        )
    }

    private fun rowToWallet(row: ResultRow): Wallet {

        return Wallet(
            id = row[Wallets.id],
            ownerId = row[Wallets.ownerId],
            balance = row[Wallets.balance]
        )
    }
}