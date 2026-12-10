package org.linphone.models.callsession

import org.junit.Assert.assertEquals
import org.junit.Test

class CallLabelFormatterTest {
    private val me = CallConnection(
        type = ConnectionTypes.STATION,
        dir = ConnectionDirections.INVOKING,
        userName = "Stewart Draper",
        userNum = "1001",
        answered = true
    )
    private val outsideParty = CallConnection(
        type = ConnectionTypes.TRUNK,
        dir = ConnectionDirections.INVOKED,
        caller = "1001",
        called = "+447921910119",
        calledName = "Caller 07921 910119"
    )

    private fun outgoing(hgName: String? = null, ovfOut: Int = 0, xfrToDevType: String? = null) = CallSegment(
        type = SessionCallTypes.EXTERNAL,
        dir = SessionCallDirections.OUTGOING,
        conns = listOf(me, outsideParty),
        hgName = hgName,
        ovfOut = ovfOut,
        xfrToDevType = xfrToDevType
    )

    // Matches the one contact's number only
    private fun contacts(contactNumber: String = "+447921910119"): (String) -> String? =
        { number -> if (number == contactNumber) "Jane Contact" else null }

    @Test
    fun `names the outside party from the contact with its number, over the name the network gave`() {
        assertEquals(
            "Stewart Draper ➔ Jane Contact",
            CallLabelFormatter.callLabel(outgoing(), "GB", contacts())
        )
    }

    @Test
    fun `keeps the network's name when no contact has the number`() {
        assertEquals(
            "Stewart Draper ➔ Caller 07921 910119",
            CallLabelFormatter.callLabel(outgoing(), "GB", contacts("+441132496000"))
        )
    }

    @Test
    fun `keeps a hunt group's name, whatever contact has the outside number`() {
        assertEquals(
            "Stewart Draper ➔ Sales",
            CallLabelFormatter.callLabel(outgoing(hgName = "Sales", ovfOut = 1, xfrToDevType = "Group"), "GB", contacts())
        )
    }
}
