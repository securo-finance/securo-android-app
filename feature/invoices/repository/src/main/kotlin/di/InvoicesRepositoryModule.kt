package com.usesecuro.feature.invoices.repository.di

import com.usesecuro.feature.invoices.repository.ServerInvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repository.ServerInvoicesRepository
import com.usesecuro.feature.invoices.repository.ServerProductsRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.ProductsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface InvoicesRepositoryModule {
    @Binds
    fun bindsInvoicesRepository(repository: ServerInvoicesRepository): InvoicesRepository

    @Binds
    fun bindsInvoiceSchedulesRepository(repository: ServerInvoiceSchedulesRepository): InvoiceSchedulesRepository

    @Binds
    fun bindsProductsRepository(repository: ServerProductsRepository): ProductsRepository
}
