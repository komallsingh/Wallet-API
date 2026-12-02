package org.example.service

class WalletNotFoundException :
    RuntimeException("Wallet does not exist")

class InsufficientFundsException :
    RuntimeException("Insufficient wallet balance")