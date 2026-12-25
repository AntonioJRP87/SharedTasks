package com.antonio.sharedtasks.data.di

import com.antonio.sharedtasks.data.repository.ActivityRepositoryImpl
import com.antonio.sharedtasks.data.repository.DeviceRepositoryImpl
import com.antonio.sharedtasks.data.repository.ExportRepositoryImpl
import com.antonio.sharedtasks.data.repository.HouseholdChangeHandler
import com.antonio.sharedtasks.data.repository.HouseholdIdProviderImpl
import com.antonio.sharedtasks.data.repository.HouseholdRepositoryImpl
import com.antonio.sharedtasks.data.repository.NoticeLogRepositoryImpl
import com.antonio.sharedtasks.data.repository.PreferencesRepositoryImpl
import com.antonio.sharedtasks.data.repository.ProfileRepositoryImpl
import com.antonio.sharedtasks.data.repository.TaskRepositoryImpl
import com.antonio.sharedtasks.data.source.Connectivity
import com.antonio.sharedtasks.data.source.FirestoreConnectivity
import com.antonio.sharedtasks.data.source.FirestoreHouseholdSource
import com.antonio.sharedtasks.data.source.FirestoreLocalDataCleaner
import com.antonio.sharedtasks.data.source.FunctionsPairingSource
import com.antonio.sharedtasks.data.source.FirestoreNoticeSource
import com.antonio.sharedtasks.data.source.FirestoreTaskSource
import com.antonio.sharedtasks.data.source.FirestoreUserSource
import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import com.antonio.sharedtasks.data.source.HouseholdSource
import com.antonio.sharedtasks.data.source.LocalDataCleaner
import com.antonio.sharedtasks.data.source.NoticeSource
import com.antonio.sharedtasks.data.source.PairingSource
import com.antonio.sharedtasks.data.source.TaskSource
import com.antonio.sharedtasks.data.source.UserSource
import com.antonio.sharedtasks.domain.household.PairingEvents
import com.antonio.sharedtasks.domain.repository.ActivityRepository
import com.antonio.sharedtasks.domain.repository.DeviceRepository
import com.antonio.sharedtasks.domain.repository.ExportRepository
import com.antonio.sharedtasks.domain.repository.HouseholdRepository
import com.antonio.sharedtasks.domain.repository.NoticeLogRepository
import com.antonio.sharedtasks.domain.repository.PreferencesRepository
import com.antonio.sharedtasks.domain.repository.ProfileRepository
import com.antonio.sharedtasks.domain.repository.TaskRepository
import org.koin.dsl.bind
import org.koin.dsl.module

// These need a CurrentUser (authentication, KAN-82), which does not exist yet; nothing asks for them until it does.
val dataModule = module {
    single<TaskSource> { FirestoreTaskSource() }
    single<UserSource> { FirestoreUserSource() }
    single<NoticeSource> { FirestoreNoticeSource() }
    single<HouseholdSource> { FirestoreHouseholdSource() }

    single<PairingSource> { FunctionsPairingSource() }
    single<Connectivity> { FirestoreConnectivity(get()) }
    single<HouseholdIdProvider> { HouseholdIdProviderImpl(get(), get()) }
    single<HouseholdRepository> { HouseholdRepositoryImpl(get(), get(), get(), get()) }
    single<LocalDataCleaner> { FirestoreLocalDataCleaner() }
    // One instance for both: the screen collects the events of the handler that is watching. Whoever signs a person in
    // has to call `run()` (KAN-82).
    single { HouseholdChangeHandler(get(), get(), get(), get()) } bind PairingEvents::class

    single<TaskRepository> { TaskRepositoryImpl(get(), get()) }
    single<ActivityRepository> { ActivityRepositoryImpl(get(), get()) }
    single<ProfileRepository> { ProfileRepositoryImpl(get(), get()) }
    single<PreferencesRepository> { PreferencesRepositoryImpl(get(), get()) }
    single<DeviceRepository> { DeviceRepositoryImpl(get(), get()) }
    single<NoticeLogRepository> { NoticeLogRepositoryImpl(get(), get()) }
    single<ExportRepository> { ExportRepositoryImpl(get(), get(), get(), get(), get()) }
}
