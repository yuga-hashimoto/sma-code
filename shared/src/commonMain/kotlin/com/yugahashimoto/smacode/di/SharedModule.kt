package com.yugahashimoto.smacode.di

import com.yugahashimoto.smacode.runtime.platformRuntimeFeatureFlags
import org.koin.core.module.Module
import org.koin.dsl.module

val sharedModule: Module =
    module {
        single { platformRuntimeFeatureFlags }
    }
