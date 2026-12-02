package org.example.repository

import org.jetbrains.exposed.sql.Table
import java.util.UUID

object Wallets : Table("wallets") {
    val id = varchar("id", 36)
    val ownerId = varchar("owner_id", 255)
    val balance = decimal("balance", 12, 2)
    override val primaryKey = PrimaryKey(id)
}

object WalletTransactions : Table("wallet_transactions") {
    val id = uuid("id").clientDefault {
        UUID.randomUUID()
    }
    val walletId = varchar("wallet_id", 36)
    val amount = decimal("amount", 12, 2)
    val type = varchar("type", 10)
    override val primaryKey = PrimaryKey(id)

    init {
        foreignKey(walletId to Wallets.id)
    }
}