package com.syncplay.app.core.connection

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify

class DeviceNameManagerTest {

    private lateinit var mockContext: Context
    private lateinit var mockPrefs: SharedPreferences
    private lateinit var mockEditor: SharedPreferences.Editor

    @Before
    fun setUp() {
        mockContext = mock(Context::class.java)
        mockPrefs = mock(SharedPreferences::class.java)
        mockEditor = mock(SharedPreferences.Editor::class.java)

        `when`(mockContext.getSharedPreferences(anyString(), anyInt())).thenReturn(mockPrefs)
        `when`(mockPrefs.edit()).thenReturn(mockEditor)
        `when`(mockEditor.putString(anyString(), anyString())).thenReturn(mockEditor)
    }

    @Test
    fun testGetCustomDeviceName_returnsSavedNameWhenPresent() {
        `when`(mockPrefs.getString("key_custom_device_name", null)).thenReturn("Realme GT 7T")

        val manager = DeviceNameManager(mockContext)
        val name = manager.getDeviceName()

        assertEquals("Realme GT 7T", name)
    }

    @Test
    fun testSetCustomDeviceName_trimsWhitespaceAndSaves() {
        `when`(mockPrefs.getString("key_custom_device_name", null)).thenReturn(null)

        val manager = DeviceNameManager(mockContext)
        manager.setDeviceName("   Redmi Note 7 Pro   ")

        verify(mockEditor).putString("key_custom_device_name", "Redmi Note 7 Pro")
        assertEquals("Redmi Note 7 Pro", manager.getDeviceName())
    }

    @Test
    fun testSetCustomDeviceName_emptyStringFallsBackToDefault() {
        `when`(mockPrefs.getString("key_custom_device_name", null)).thenReturn(null)

        val manager = DeviceNameManager(mockContext)
        manager.setDeviceName("   ")

        val defaultName = DeviceNameManager.getDefaultSystemDeviceName()
        assertEquals(defaultName, manager.getDeviceName())
    }
}
