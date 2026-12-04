package org.example.messaging

interface WalletEventPublisher {
    fun publish(event: WalletEvent)
}