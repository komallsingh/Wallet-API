
package org.example.service

class IdempotencyConflictException : RuntimeException(
    "Idempotency key was already used with a different request"
)
