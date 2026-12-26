package com.dashpilotauto.app
import com.dashpilotauto.app.engine.RealOperationConfig
import com.dashpilotauto.app.engine.SimulatorExecutionPolicy as Policy
import org.junit.Assert.*
import org.junit.Test

class SimulatorExecutionPolicyTest {
    @Test fun mainRequiresOptIn() {
        assertFalse(Policy.actionAllowed(Policy.MAIN, Policy.SIM, false))
        assertTrue(Policy.actionAllowed(Policy.MAIN, Policy.SIM, true))
    }
    @Test fun realNeverAllowedThroughSimulator() {
        assertFalse(Policy.actionAllowed(Policy.MAIN, "com.doordash.driverapp", true))
        assertFalse(Policy.actionAllowed(Policy.LAB, "com.doordash.driverapp", true))
    }
    @Test fun labRemainsAvailable() {
        assertTrue(Policy.actionAllowed(Policy.LAB, Policy.SIM, false))
    }
    @Test fun otherPackageOrNoWindowRejected() {
        assertFalse(Policy.actionAllowed(Policy.MAIN, null, true))
        assertFalse(Policy.actionAllowed(Policy.MAIN, "com.android.settings", true))
        assertFalse(Policy.actionAllowed("com.other.app", Policy.SIM, true))
    }
    @Test fun simulatorAndRealRouteAreMutuallyExclusive() {
        val real = RealOperationConfig(true, true, false, true)
        assertTrue(real.routeAllowed)
        assertFalse(real.copy(simulatorEnabled = true).routeAllowed)
        assertFalse(real.copy(simulatorEnabled = true).messagesAllowed)
    }
    @Test fun emergencyStopsBothModes() {
        val running = RealOperationConfig(true, true, true, true, true)
        val stopped = running.copy(master = false, armed = false, simulatorEnabled = false)
        assertFalse(stopped.routeAllowed)
        assertFalse(Policy.actionAllowed(Policy.MAIN, Policy.SIM, stopped.simulatorEnabled))
        assertFalse(stopped.messagesAllowed)
    }
}
