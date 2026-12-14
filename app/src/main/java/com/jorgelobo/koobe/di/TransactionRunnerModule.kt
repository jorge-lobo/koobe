package com.jorgelobo.koobe.di

import com.jorgelobo.koobe.data.repository.TransactionRunnerImpl
import com.jorgelobo.koobe.domain.repository.TransactionRunner
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class TransactionRunnerModule {

    @Binds
    abstract fun bindTransactionRunner(
        implementation: TransactionRunnerImpl
    ): TransactionRunner
}