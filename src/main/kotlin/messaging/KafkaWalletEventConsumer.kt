
package org.example.messaging

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.errors.WakeupException
import org.apache.kafka.common.serialization.StringDeserializer
import org.example.config.DatabaseFactory
import java.sql.Connection
import java.time.Duration
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.sql.DataSource

class KafkaWalletEventConsumer(
    private val dataSource: DataSource = DatabaseFactory.getDataSource()
) {

    private val running = AtomicBoolean(false)
    private val consumerReference =
        AtomicReference<KafkaConsumer<String, String>?>(null)

    private var consumerThread: Thread? = null

    companion object {
        private const val TOPIC = "wallet-events"
        private const val GROUP_ID = "wallet-event-consumer-group"
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return

        consumerThread = Thread {
            runConsumer()
        }.apply {
            name = "wallet-event-consumer"
            isDaemon = true
            start()
        }
    }

    private fun runConsumer() {
        while (running.get()) {
            var consumer: KafkaConsumer<String, String>? = null

            try {
                val properties = Properties().apply {
                    put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:29092")
                    put(ConsumerConfig.GROUP_ID_CONFIG, GROUP_ID)
                    put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                        StringDeserializer::class.java.name)
                    put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                        StringDeserializer::class.java.name)
                    put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest")
                    put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false")
                }

                consumer = KafkaConsumer(properties)
                consumerReference.set(consumer)
                consumer.subscribe(listOf(TOPIC))

                println("Kafka consumer started")

                while (running.get()) {
                    val records = consumer.poll(Duration.ofMillis(500))

                    for (record in records) {
                        val event = Json.decodeFromString<WalletEvent>(record.value())

                        if (recordEventIfNew(event.eventId)) {
                            println("New Kafka event processed: ${event.eventId}")
                            println("Type: ${event.eventType}")
                            println("Wallet: ${event.walletId}")
                        } else {
                            println("Duplicate Kafka event skipped: ${event.eventId}")
                        }
                    }

                    if (!records.isEmpty) {
                        consumer.commitSync()
                    }
                }

            } catch (exception: WakeupException) {
                if (running.get()) {
                    println("Kafka consumer interrupted unexpectedly")
                }
            } catch (exception: Exception) {
                if (running.get()) {
                    println("Kafka consumer error: ${exception.message}")
                    try {
                        Thread.sleep(3000)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                }
            } finally {
                consumerReference.compareAndSet(consumer, null)
                consumer?.close()
            }
        }

        println("Kafka consumer stopped")
    }

    private fun recordEventIfNew(eventId: String): Boolean =
        dataSource.connection.use { connection ->
            connection.prepareStatement(
                """
                INSERT INTO processed_events(event_id)
                VALUES (?)
                ON CONFLICT (event_id) DO NOTHING
                """.trimIndent()
            ).use {
                it.setString(1, eventId)
                it.executeUpdate() == 1
            }
        }

    fun close() {
        running.set(false)
        consumerReference.get()?.wakeup()
        consumerThread?.join(5000)
    }
}
