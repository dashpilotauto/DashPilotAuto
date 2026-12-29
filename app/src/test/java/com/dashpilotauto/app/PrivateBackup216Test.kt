package com.dashpilotauto.app
import com.dashpilotauto.app.engine.PrivateBackup216
import org.junit.Assert.*
import org.junit.Test
class PrivateBackup216Test {
    @Test fun roundTripAndIsolation(){
        val p="safe phrase 1234".toCharArray()
        val a=PrivateBackup216.encrypt("sample".toByteArray(),p,"a@example.invalid")
        val b=PrivateBackup216.encrypt("sample".toByteArray(),p,"a@example.invalid")
        assertNotEquals(a,b)
        assertEquals("sample",PrivateBackup216.decrypt(a,p,"a@example.invalid").toString(Charsets.UTF_8))
        assertTrue(runCatching{PrivateBackup216.decrypt(a,p,"b@example.invalid")}.isFailure)
        assertTrue(runCatching{PrivateBackup216.decrypt(a,"incorrect passphrase".toCharArray(),"a@example.invalid")}.isFailure)
    }
}
