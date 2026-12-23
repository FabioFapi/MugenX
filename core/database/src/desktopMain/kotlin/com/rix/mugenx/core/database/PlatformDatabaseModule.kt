package com.rix.mugenx.core.database

import androidx.room.Room
import com.rix.mugenx.core.common.AppPaths
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformDatabaseModule: Module = module {
    single {
        val paths: AppPaths = get()
        DatabaseBuilderFactory { fileName -> Room.databaseBuilder<MugenXDatabase>(name = (paths.files / fileName).toString()) }
    }
}
