package com.jorgelobo.koobe.domain.repository

/**
 * Executes a block of operations atomically.
 */
interface TransactionRunner {

    /**
     * Executes the given block within a transaction.
     *
     * @param block Operations to execute.
     * @return The result of the executed block.
     */
    suspend fun <T> withTransaction(
        block: suspend () -> T
    ): T
}