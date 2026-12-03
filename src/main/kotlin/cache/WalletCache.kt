package org.example.cache

import kotlinx.serialization.Serializable
import org.example.model.Wallet
import java.math.BigDecimal

@Serializable
data class WalletCache(
    val id: String,
    val ownerId: String,
    val balance: String
) {
    fun toWallet(): Wallet {
        return Wallet(
            id = id,
            ownerId = ownerId,
            balance = BigDecimal(balance)
        )
    }

    companion object {
        fun fromWallet(wallet: Wallet): WalletCache {
            return WalletCache(
                id = wallet.id,
                ownerId = wallet.ownerId,
                balance = wallet.balance.toPlainString()
            )
        }
    }
}