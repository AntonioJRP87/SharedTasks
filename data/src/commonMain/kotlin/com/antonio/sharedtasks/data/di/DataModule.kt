package com.antonio.sharedtasks.data.di

import com.antonio.sharedtasks.data.repository.ActivityRepositoryImpl
import com.antonio.sharedtasks.data.repository.DeviceRepositoryImpl
import com.antonio.sharedtasks.data.repository.ExportRepositoryImpl
import com.antonio.sharedtasks.data.repository.NoticeLogRepositoryImpl
import com.antonio.sharedtasks.data.repository.PreferencesRepositoryImpl
import com.antonio.sharedtasks.data.repository.ProfileRepositoryImpl
import com.antonio.sharedtasks.data.repository.TaskRepositoryImpl
import com.antonio.sharedtasks.data.source.FirestoreHouseholdSource
import com.antonio.sharedtasks.data.source.FirestoreNoticeSource
import com.antonio.sharedtasks.data.source.FirestoreTaskSource
import com.antonio.sharedtasks.data.source.FirestoreUserSource
import com.antonio.sharedtasks.data.source.HouseholdSource
import com.antonio.sharedtasks.data.source.NoticeSource
import com.antonio.sharedtasks.data.source.TaskSource
import com.antonio.sharedtasks.data.source.UserSource
import com.antonio.sharedtasks.domain.repository.ActivityRepository
import com.antonio.sharedtasks.domain.repository.DeviceRepository
import com.antonio.sharedtasks.domain.repository.ExportRepository
import com.antonio.sharedtasks.domain.repository.NoticeLogRepository
import com.antonio.sharedtasks.domain.repository.PreferencesRepository
import com.antonio.sharedtasks.domain.repository.ProfileRepository
import com.antonio.sharedtasks.domain.repository.TaskRepository
import org.koin.dsl.module

// These need a CurrentUser (authentication, KAN-82) and a HouseholdIdProvider (pairing, spec 006), which do not
// exist yet; nothing asks for these repositories until they do.
val dataModule = module {
    single<TaskSource> { FirestoreTaskSource() }
    single<UserSource> { FirestoreUserSource() }
    single<NoticeSource> { FirestoreNoticeSource() }
    single<HouseholdSource> { FirestoreHouseholdSource() }

    single<TaskRepository> { TaskRepositoryImpl(get(), get()) }
    single<ActivityRepository> { ActivityRepositoryImpl(get(), get()) }
    single<ProfileRepository> { ProfileRepositoryImpl(get(), get()) }
    single<PreferencesRepository> { PreferencesRepositoryImpl(get(), get()) }
    single<DeviceRepository> { DeviceRepositoryImpl(get(), get()) }
    single<NoticeLogRepository> { NoticeLogRepositoryImpl(get(), get()) }
    single<ExportRepository> { ExportRepositoryImpl(get(), get(), get(), get(), get()) }
}
