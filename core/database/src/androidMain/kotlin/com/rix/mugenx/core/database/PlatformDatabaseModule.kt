package com.rix.mugenx.core.database

import androidx.room.Room
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformDatabaseModule: Module = module {
    single {
        val context = androidContext().applicationContext
        DatabaseBuilderFactory { fileName ->
            Room.databaseBuilder<MugenXDatabase>(context = context, name = context.getDatabasePath(fileName).absolutePath)
        }
    }
}
