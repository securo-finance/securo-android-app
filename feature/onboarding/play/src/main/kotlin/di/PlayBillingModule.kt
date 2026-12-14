package com.usesecuro.feature.onboarding.play.di

import android.content.Context
import com.usesecuro.feature.onboarding.play.GooglePlayStore
import com.usesecuro.feature.onboarding.play.PlaySubscriptionStore
import com.usesecuro.feature.onboarding.play.PurchaseAccountId
import com.usesecuro.feature.onboarding.play.R
import com.usesecuro.feature.onboarding.play.SellerApi
import com.usesecuro.feature.onboarding.repositoryapi.SubscriptionStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import javax.inject.Singleton

/** Fills the welcome screen's optional store with Google Play (only the Play build has this module). */
@Module
@InstallIn(SingletonComponent::class)
internal object PlayBillingModule {
    @Provides
    @Singleton
    fun subscriptionStore(@ApplicationContext context: Context, client: OkHttpClient): SubscriptionStore {
        val accountId = PurchaseAccountId(context)
        return PlaySubscriptionStore(
            seller = SellerApi(client, context.getString(R.string.feature_onboarding_play_billing_server).toHttpUrl()),
            play = GooglePlayStore(context),
            accountId = accountId::get,
            packageName = context.packageName,
        )
    }
}
