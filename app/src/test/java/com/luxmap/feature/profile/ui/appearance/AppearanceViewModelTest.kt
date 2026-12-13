package com.luxmap.feature.profile.ui.appearance

import com.luxmap.core.theme.ThemeMode
import com.luxmap.core.theme.ThemePreferences
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppearanceViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val stored = MutableStateFlow(ThemeMode.DARK)
    private val preferences = mockk<ThemePreferences>(relaxed = true) { every { themeMode } returns stored }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `shows the stored choice`() =
        runTest(dispatcher) {
            val vm = AppearanceViewModel(preferences)
            advanceUntilIdle()
            assertEquals(ThemeMode.DARK, vm.themeMode.value)
        }

    @Test
    fun `choosing a mode stores it`() =
        runTest(dispatcher) {
            val vm = AppearanceViewModel(preferences)
            vm.select(ThemeMode.LIGHT)
            advanceUntilIdle()
            coVerify { preferences.setThemeMode(ThemeMode.LIGHT) }
        }

    @Test
    fun `every mode has a Vietnamese label`() {
        assertEquals("Theo hệ thống", ThemeMode.SYSTEM.label())
        assertEquals("Sáng", ThemeMode.LIGHT.label())
        assertEquals("Tối", ThemeMode.DARK.label())
    }
}
