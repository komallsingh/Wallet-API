package org.example.messaging

import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.errors.WakeupException
import org.apache.kafka.common.serialization.StringDeserializer
import java.time.Duration
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class KafkaWalletEventConsumer {

    private val running = AtomicBoolean(false)

    private val consumerReference =
        AtomicReference<KafkaConsumer<String, String>?>(null)

    private var consumerThread: Thread? = null

    companion object {
        private const val TOPIC = "wallet-events"
        private const val GROUP_ID = "wallet-event-consumer-group"
    }

    fun start() {

        if (!running.compareAndSet(false, true)) {
            return
        }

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
                val properties = Properties()

                properties[ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG] =
                    "localhost:29092"

                properties[ConsumerConfig.GROUP_ID_CONFIG] = GROUP_ID

                properties[ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG] =
                    StringDeserializer::class.java.name

                properties[ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG] =
                    StringDeserializer::class.java.name

                properties[ConsumerConfig.AUTO_OFFSET_RESET_CONFIG] = "earliest"

                properties[ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG] = "false"

                consumer = KafkaConsumer(properties)

                consumerReference.set(consumer)

                consumer.subscribe(listOf(TOPIC))

                println("Kafka consumer started")

                while (running.get()) {

                    val records = consumer.poll(Duration.ofMillis(500))

                    for (record in records) {
                        println("Kafka event received:")
                        println("Topic: ${record.topic()}")
                        println("Key: ${record.key()}")
                        println("Value: ${record.value()}")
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

    fun close() {

        running.set(false)

        consumerReference.get()?.wakeup()

        consumerThread?.join(5000)
    }
}