package org.example.service

import org.example.model.Wallet
import org.example.result.DebitResult
import java.math.BigDecimal
import java.util.UUID

class WalletService {

    private val wallets = mutableMapOf<String, Wallet>()

    // CREATE
    fun createWallet(
        ownerId: String,
        initialBalance: BigDecimal
    ): Wallet {

        require(ownerId.isNotBlank()) {
            "Owner ID cannot be empty"
        }

        require(initialBalance >= BigDecimal.ZERO) {
            "Initial balance cannot be negative"
        }

        val wallet = Wallet(
            id = UUID.randomUUID().toString(),
            ownerId = ownerId,
            balance = initialBalance
        )

        wallets[wallet.id] = wallet

        return wallet
    }

    // READ
    fun getWallet(id: String): Wallet {
        return wallets[id]
            ?: throw WalletNotFoundException()
    }

    // CREDIT
    fun credit(
        id: String,
        amount: BigDecimal
    ): Wallet {

        require(amount > BigDecimal.ZERO) {
            "Credit amount must be positive"
        }

        val wallet = getWallet(id)

        val updatedWallet = wallet.copy(
            balance = wallet.balance.add(amount)
        )

        wallets[id] = updatedWallet

        return updatedWallet
    }

    // DEBIT
    fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet {

        val wallet = getWallet(id)

        return when (val result = debit(wallet, amount)) {

            is DebitResult.Success -> {
                wallets[id] = result.updatedWallet
                result.updatedWallet
            }

            DebitResult.InsufficientFunds -> {
                throw InsufficientFundsException()
            }

            DebitResult.WalletNotFound -> {
                throw WalletNotFoundException()
            }
        }
    }

    // EXISTING DOMAIN DEBIT LOGIC
    fun debit(
        wallet: Wallet?,
        amount: BigDecimal
    ): DebitResult {

        require(amount > BigDecimal.ZERO) {
            "Debit amount must be positive"
        }

        return when {
            wallet == null -> {
                DebitResult.WalletNotFound
            }

            wallet.balance < amount -> {
                DebitResult.InsufficientFunds
            }

            else -> {
                val updatedWallet = wallet.copy(
                    balance = wallet.balance.subtract(amount)
                )

                DebitResult.Success(updatedWallet)
            }
        }
    }
}