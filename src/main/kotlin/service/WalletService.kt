package org.example.service

import org.example.model.Wallet
import org.example.result.DebitResult
import java.math.BigDecimal

class WalletService {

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