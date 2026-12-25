package com.antonio.sharedtasks.data.di

import com.antonio.sharedtasks.data.fake.FakeCurrentUser
import com.antonio.sharedtasks.data.fake.FakePairingSource
import com.antonio.sharedtasks.data.repository.HouseholdChangeHandler
import com.antonio.sharedtasks.data.source.HouseholdIdProvider
import com.antonio.sharedtasks.data.source.LocalDataCleaner
import com.antonio.sharedtasks.data.source.PairingSource
import com.antonio.sharedtasks.domain.household.PairingEvents
import com.antonio.sharedtasks.domain.model.PersonId
import com.antonio.sharedtasks.domain.repository.CurrentUser
import com.antonio.sharedtasks.domain.repository.HouseholdRepository
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertSame

class DataModuleTest {

    // What the app does not have yet (the signed-in person) and the one piece that needs Firebase just to be built.
    private val outside = module {
        single<CurrentUser> { FakeCurrentUser(PersonId("ana")) }
        single<PairingSource> { FakePairingSource() }
    }

    private fun koin(): Koin = koinApplication { modules(dataModule, outside) }.koin

    @Test
    fun thePairingPiecesCanBeBuilt() {
        val koin = koin()

        assertNotNull(koin.get<HouseholdRepository>())
        assertNotNull(koin.get<HouseholdIdProvider>())
        assertNotNull(koin.get<LocalDataCleaner>())
        assertNotNull(koin.get<HouseholdChangeHandler>())
    }

    @Test
    fun theEventsAreThoseOfTheHandlerThatEmitsThem() {
        val koin = koin()

        assertSame<PairingEvents>(koin.get<HouseholdChangeHandler>(), koin.get<PairingEvents>())
    }
}
