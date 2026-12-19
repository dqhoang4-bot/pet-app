package com.pethealth.passport.data.local

interface TransactionRunner {
    suspend fun <R> runInTransaction(block: suspend () -> R): R
}

object DirectTransactionRunner : TransactionRunner {
    override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
}
