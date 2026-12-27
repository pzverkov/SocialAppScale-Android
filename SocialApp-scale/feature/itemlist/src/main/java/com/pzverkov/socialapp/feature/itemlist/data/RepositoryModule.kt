package com.pzverkov.socialapp.feature.itemlist.data

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import retrofit2.Retrofit

@ContributesTo(AppScope::class)
interface ItemDataProviders {

    @Provides
    @SingleIn(AppScope::class)
    fun provideSocialAppApi(retrofit: Retrofit): SocialAppApi {
        return retrofit.create(SocialAppApi::class.java)
    }

    // cacheDir stays out of backups and the system may clear it, which suits a copy of server data.
    @Provides
    @SingleIn(AppScope::class)
    fun provideItemDiskCache(context: Context): ItemDiskCache = ItemDiskCache(context.cacheDir)
}
