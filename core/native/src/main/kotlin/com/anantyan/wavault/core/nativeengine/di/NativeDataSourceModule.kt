package com.anantyan.wavault.core.nativeengine.di

import com.anantyan.wavault.core.nativeengine.ArchiveImportDataSource
import com.anantyan.wavault.core.nativeengine.RustArchiveImportDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NativeDataSourceModule {

    @Binds
    @Singleton
    abstract fun bindArchiveImportDataSource(
        impl: RustArchiveImportDataSource,
    ): ArchiveImportDataSource
}
