package com.dashpilotauto.app

import com.dashpilotauto.app.engine.FieldMath215R2
import org.junit.Assert.*
import org.junit.Test

class FieldMath215R2Test {
    @Test fun boundedInputs() {
        assertNull(FieldMath215R2.number("NaN",0.0,100.0))
        assertNull(FieldMath215R2.number("Infinity",0.0,100.0))
        assertNull(FieldMath215R2.number("-1",0.0,100.0))
        assertEquals(12.5,FieldMath215R2.number("12,5",0.0,100.0)!!,0.001)
    }
    @Test fun odometerAndReturn() {
        assertNull(FieldMath215R2.mileage(20.0,10.0))
        assertEquals(15.0,FieldMath215R2.mileage(100.0,115.0)!!,0.001)
        assertEquals(7.0,FieldMath215R2.returnCost(10.0,0.5,2.0),0.001)
    }
}
