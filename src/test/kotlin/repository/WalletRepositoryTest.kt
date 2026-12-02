package repository


import org.example.config.DatabaseFactory
import org.example.service.InsufficientFundsException
import org.example.service.WalletNotFoundException
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import org.example.repository.ExposedWalletRepository
class WalletRepositoryTest {

    @Test
    fun `wallet operations persist in postgres`() {

        val database = DatabaseFactory.init()

        try {

            val repository = ExposedWalletRepository(database)

            val wallet = repository.createWallet(
                "TEST_USER",
                BigDecimal("500.00")
            )

            assertEquals(
                BigDecimal("500.00"),
                repository.getWallet(wallet.id).balance
            )

            repository.credit(
                wallet.id,
                BigDecimal("200.00")
            )

            assertEquals(
                BigDecimal("700.00"),
                repository.getWallet(wallet.id).balance
            )

            repository.debit(
                wallet.id,
                BigDecimal("100.00")
            )

            assertEquals(
                BigDecimal("600.00"),
                repository.getWallet(wallet.id).balance
            )

        } finally {
            DatabaseFactory.close()
        }
    }

    @Test
    fun `overdraw is rejected without changing balance`() {

        val database = DatabaseFactory.init()

        try {

            val repository = ExposedWalletRepository(database)

            val wallet = repository.createWallet(
                "TEST_USER",
                BigDecimal("100.00")
            )

            assertThrows(InsufficientFundsException::class.java) {
                repository.debit(
                    wallet.id,
                    BigDecimal("500.00")
                )
            }

            assertEquals(
                BigDecimal("100.00"),
                repository.getWallet(wallet.id).balance
            )

        } finally {
            DatabaseFactory.close()
        }
    }

    @Test
    fun `unknown wallet throws not found`() {

        val database = DatabaseFactory.init()

        try {

            val repository = ExposedWalletRepository(database)

            assertThrows(WalletNotFoundException::class.java) {
                repository.getWallet("unknown-wallet")
            }

        } finally {
            DatabaseFactory.close()
        }
    }
}