package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.VistaHealthSample
import com.galaxyrio.gracelauncher.data.vistaCpuPercent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VistaHealthTest {
    private fun sample(elapsed: Long, cpu: Long) = VistaHealthSample(
        capturedAt = 0L, elapsedMs = elapsed, processCpuMs = cpu,
        processPssKiB = null, heapUsedBytes = 0L, batteryPercent = null,
        batteryTemperatureTenthsC = null, batteryCharging = null,
        systemPowerSave = false, thermalStatus = null,
    )

    @Test fun cpuBetweenSamplesIsRelativeToOneCore() {
        assertEquals(25.0, vistaCpuPercent(sample(1000, 100), sample(2000, 350))!!, 0.001)
        assertEquals(150.0, vistaCpuPercent(sample(1000, 100), sample(2000, 1600))!!, 0.001)
        assertEquals(0.0, vistaCpuPercent(sample(1000, 100), sample(2000, 100))!!, 0.001)
    }

    @Test fun invalidOrReversedSamplesAreNotReported() {
        assertNull(vistaCpuPercent(sample(1000, 100), sample(1000, 200)))
        assertNull(vistaCpuPercent(sample(1000, 100), sample(999, 200)))
        assertNull(vistaCpuPercent(sample(1000, 100), sample(2000, 99)))
    }
}
