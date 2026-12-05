package org.example.messaging

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.example.repository.OutboxRepository
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class OutboxPublisher(
    private val repository: OutboxRepository,
    private val kafkaPublisher: KafkaWalletEventPublisher
) {

    private val running = AtomicBoolean(false)

    private val executor = Executors.newSingleThreadScheduledExecutor()

    fun start() {

        if (!running.compareAndSet(false, true)) {
            return
        }

        println("Outbox publisher started")

        executor.scheduleWithFixedDelay(
            {
                try {
                    publishPendingEvents()
                } catch (exception: Exception) {
                    println(
                        "Outbox polling failed: ${exception.message}"
                    )
                }
            },
            0,
            1,
            TimeUnit.SECONDS
        )
    }

    private fun publishPendingEvents() {

        val records = repository.claimBatch(20)

        for (record in records) {

            try {

                val event = Json.decodeFromString<WalletEvent>(
                    record.payload
                )

                kafkaPublisher.publish(event)

                repository.markPublished(record.id)

                println(
                    "Outbox event published: ${record.id}"
                )

            } catch (exception: Exception) {

                println(
                    "Outbox publishing failed for ${record.id}: " +
                            exception.message
                )

                try {
                    repository.markFailed(
                        record.id,
                        exception.message ?: "Unknown Kafka error"
                    )
                } catch (databaseException: Exception) {
                    println(
                        "Could not update failed outbox event: " +
                                databaseException.message
                    )
                }
            }
        }
    }

    fun close() {

        running.set(false)

        executor.shutdown()

        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow()
            }
        } catch (exception: InterruptedException) {
            executor.shutdownNow()
            Thread.currentThread().interrupt()
        }

        println("Outbox publisher stopped")
    }
}