package com.basketplaybook

import android.app.Application
import com.basketplaybook.data.AppDatabase
import com.basketplaybook.data.PlayRepository

class BasketPlayBookApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val playRepository: PlayRepository by lazy { PlayRepository(database.playDao()) }
}
