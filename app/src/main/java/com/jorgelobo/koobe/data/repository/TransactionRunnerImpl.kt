package com.jorgelobo.koobe.data.repository

import androidx.room.withTransaction
import com.jorgelobo.koobe.data.local.KoobeDatabase
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import javax.inject.Inject

class TransactionRunnerImpl @Inject constructor(
    private val database: KoobeDatabase
) : TransactionRunner {

    override suspend fun <T> withTransaction(block: suspend () -> T): T =
        database.withTransaction { block() }
}