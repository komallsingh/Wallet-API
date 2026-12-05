package org.example.messaging

data class OutboxRecord(
    val id: String,
    val payload: String
)