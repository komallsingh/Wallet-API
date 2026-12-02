package service

import org.example.model.Wallet
import org.example.result.DebitResult
import org.example.service.WalletService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class WalletServiceTest {

    private val service = WalletService()

    @Test
    fun `debit succeeds when balance is sufficient`() {

        val wallet = Wallet(
            id = "W1",
            ownerId = "U1",
            balance = BigDecimal("500.00")
        )

        val result = service.debit(
            wallet,
            BigDecimal("100.00")
        )

        assertTrue(result is DebitResult.Success)

        val updatedWallet =
            (result as DebitResult.Success).updatedWallet

        assertEquals(
            BigDecimal("400.00"),
            updatedWallet.balance
        )
    }

    @Test
    fun `debit fails when balance is insufficient`() {

        val wallet = Wallet(
            id = "W1",
            ownerId = "U1",
            balance = BigDecimal("100.00")
        )

        val result = service.debit(
            wallet,
            BigDecimal("500.00")
        )

        assertEquals(
            DebitResult.InsufficientFunds,
            result
        )
    }

    @Test
    fun `debit fails when wallet does not exist`() {

        val result = service.debit(
            null,
            BigDecimal("100.00")
        )

        assertEquals(
            DebitResult.WalletNotFound,
            result
        )
    }

    @Test
    fun `debit rejects zero amount`() {

        val wallet = Wallet(
            id = "W1",
            ownerId = "U1",
            balance = BigDecimal("500.00")
        )

        assertThrows(IllegalArgumentException::class.java) {
            service.debit(wallet, BigDecimal.ZERO)
        }
    }

    @Test
    fun `debit rejects negative amount`() {

        val wallet = Wallet(
            id = "W1",
            ownerId = "U1",
            balance = BigDecimal("500.00")
        )

        assertThrows(IllegalArgumentException::class.java) {
            service.debit(wallet, BigDecimal("-100.00"))
        }
    }
}