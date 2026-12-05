package routes

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import org.example.module
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class WalletRoutesTest {

    @Test
    fun `complete wallet flow works successfully`() = testApplication {

        application {
            module()
        }

        // 1. CREATE WALLET

        val createResponse = client.post("/wallets") {

            contentType(ContentType.Application.Json)

            setBody(
                """
                {
                    "ownerId": "U1",
                    "initialBalance": "500.00"
                }
                """.trimIndent()
            )
        }

        assertEquals(
            HttpStatusCode.Created,
            createResponse.status
        )

        val createdJson = Json.parseToJsonElement(
            createResponse.bodyAsText()
        ).jsonObject

        val walletId = createdJson["id"]!!
            .jsonPrimitive.content

        assertEquals("500.00", createdJson["balance"]!!.jsonPrimitive.content)


        // 2. CREDIT WALLET

        val creditResponse = client.post("/wallets/$walletId/credit") {

            contentType(ContentType.Application.Json)
            header("Idempotency-Key", "credit-test-001")
            setBody("""{"amount":"200.00"}""")
        }

        assertEquals(
            HttpStatusCode.OK,
            creditResponse.status
        )

        val creditJson = Json.parseToJsonElement(
            creditResponse.bodyAsText()
        ).jsonObject

        assertEquals(
            "700.00",
            creditJson["balance"]!!.jsonPrimitive.content
        )


        // 3. DEBIT WALLET

        val debitResponse = client.post("/wallets/$walletId/debit") {

            contentType(ContentType.Application.Json)
            header("Idempotency-Key", "debit-test-001")
            setBody("""{"amount":"100.00"}""")
        }

        assertEquals(
            HttpStatusCode.OK,
            debitResponse.status
        )

        val debitJson = Json.parseToJsonElement(
            debitResponse.bodyAsText()
        ).jsonObject

        assertEquals(
            "600.00",
            debitJson["balance"]!!.jsonPrimitive.content
        )


        // 4. GET WALLET

        val getResponse = client.get("/wallets/$walletId")

        assertEquals(
            HttpStatusCode.OK,
            getResponse.status
        )

        val getJson = Json.parseToJsonElement(
            getResponse.bodyAsText()
        ).jsonObject

        assertEquals(
            "600.00",
            getJson["balance"]!!.jsonPrimitive.content
        )
    }


    @Test
    fun `unknown wallet returns 404`() = testApplication {

        application {
            module()
        }

        val response = client.get("/wallets/unknown-id")

        assertEquals(
            HttpStatusCode.NotFound,
            response.status
        )
    }


    @Test
    fun `insufficient funds returns 409`() = testApplication {

        application {
            module()
        }

        val createResponse = client.post("/wallets") {

            contentType(ContentType.Application.Json)

            setBody(
                """
                {
                    "ownerId": "U1",
                    "initialBalance": "100.00"
                }
                """.trimIndent()
            )
        }

        val json = Json.parseToJsonElement(
            createResponse.bodyAsText()
        ).jsonObject

        val walletId = json["id"]!!.jsonPrimitive.content

        val response = client.post("/wallets/$walletId/debit") {

            contentType(ContentType.Application.Json)
            header("Idempotency-Key", "insufficient-funds-test")
            setBody("""{"amount":"500.00"}""")
        }

        assertEquals(
            HttpStatusCode.Conflict,
            response.status
        )
    }


    @Test
    fun `zero amount returns 400`() = testApplication {

        application {
            module()
        }

        val createResponse = client.post("/wallets") {

            contentType(ContentType.Application.Json)

            setBody(
                """
                {
                    "ownerId": "U1",
                    "initialBalance": "500.00"
                }
                """.trimIndent()
            )
        }

        val json = Json.parseToJsonElement(
            createResponse.bodyAsText()
        ).jsonObject

        val walletId = json["id"]!!.jsonPrimitive.content

        val response = client.post("/wallets/$walletId/credit") {

            contentType(ContentType.Application.Json)
            header("Idempotency-Key", "zero-amount-test")
            setBody("""{"amount":"0"}""")
        }

        assertEquals(
            HttpStatusCode.BadRequest,
            response.status
        )
    }


    @Test
    fun `negative initial balance returns 400`() = testApplication {

        application {
            module()
        }

        val response = client.post("/wallets") {

            contentType(ContentType.Application.Json)

            setBody(
                """
                {
                    "ownerId": "U1",
                    "initialBalance": "-100.00"
                }
                """.trimIndent()
            )
        }

        assertEquals(
            HttpStatusCode.BadRequest,
            response.status
        )
    }
}