
package service

import org.example.model.Wallet
import org.example.repository.WalletRepository
import org.example.service.WalletService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class WalletServiceTest {

    private val repository = FakeWalletRepository()
    private val service = WalletService(repository)

    @Test
    fun `debit succeeds when balance is sufficient`() {
        repository.createWallet("U1", BigDecimal("500.00"))

        val wallet = repository.getWallet("W1")
        val updatedWallet = service.debit(
            wallet.id,
            BigDecimal("100.00")
        )

        assertEquals(BigDecimal("400.00"), updatedWallet.balance)
    }

    @Test
    fun `debit fails when balance is insufficient`() {
        repository.createWallet("U1", BigDecimal("100.00"))

        assertThrows(IllegalStateException::class.java) {
            service.debit("W1", BigDecimal("500.00"))
        }
    }

    @Test
    fun `debit fails when wallet does not exist`() {
        assertThrows(NoSuchElementException::class.java) {
            service.debit("UNKNOWN", BigDecimal("100.00"))
        }
    }

    @Test
    fun `debit rejects zero amount`() {
        repository.createWallet("U1", BigDecimal("500.00"))

        assertThrows(IllegalArgumentException::class.java) {
            service.debit("W1", BigDecimal.ZERO)
        }
    }

    @Test
    fun `debit rejects negative amount`() {
        repository.createWallet("U1", BigDecimal("500.00"))

        assertThrows(IllegalArgumentException::class.java) {
            service.debit("W1", BigDecimal("-100.00"))
        }
    }

    @Test
    fun `credit increases wallet balance`() {
        repository.createWallet("U1", BigDecimal("500.00"))

        val updatedWallet = service.credit(
            "W1",
            BigDecimal("200.00")
        )

        assertEquals(BigDecimal("700.00"), updatedWallet.balance)
    }
}

private class FakeWalletRepository : WalletRepository {

    private val wallets = mutableMapOf<String, Wallet>()

    override fun createWallet(
        ownerId: String,
        initialBalance: BigDecimal
    ): Wallet {
        val wallet = Wallet(
            id = "W1",
            ownerId = ownerId,
            balance = initialBalance
        )

        wallets[wallet.id] = wallet
        return wallet
    }

    override fun getWallet(id: String): Wallet {
        return wallets[id]
            ?: throw NoSuchElementException("Wallet not found: $id")
    }

    override fun credit(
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

    override fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet {
        require(amount > BigDecimal.ZERO) {
            "Debit amount must be positive"
        }

        val wallet = getWallet(id)

        check(wallet.balance >= amount) {
            "Insufficient funds"
        }

        val updatedWallet = wallet.copy(
            balance = wallet.balance.subtract(amount)
        )

        wallets[id] = updatedWallet
        return updatedWallet
    }
}
