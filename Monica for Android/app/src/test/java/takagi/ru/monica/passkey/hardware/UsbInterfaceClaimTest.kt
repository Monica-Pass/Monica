package takagi.ru.monica.passkey.hardware

import android.app.Application
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowUsbDeviceConnection
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [UsbInterfaceClaimTest.Connection::class])
class UsbInterfaceClaimTest {
    @Implements(UsbDeviceConnection::class)
    class Connection : ShadowUsbDeviceConnection() {
        companion object {
            val events = mutableListOf<String>()
            var claimed = false
            var allowClaim = true
            var report = byteArrayOf(0x06, 0xd0.toByte(), 0xf1.toByte(), 0x09, 0x01, 0xa1.toByte(), 0x01)
            var failRead = false
        }
        @Implementation override fun claimInterface(intf: UsbInterface, force: Boolean): Boolean {
            events += "claim:${intf.id}:$force"; claimed = allowClaim; return allowClaim
        }
        @Implementation override fun controlTransfer(type: Int, request: Int, value: Int, index: Int,
            buffer: ByteArray, length: Int, timeout: Int): Int {
            events += "descriptor:$index"
            check(claimed) { "usbhid still owns interface" }
            if (failRead) throw IllegalStateException("synthetic read failure")
            assertEquals(0x81, type); assertEquals(6, request); assertEquals(0x2200, value)
            report.copyInto(buffer); return report.size
        }
        @Implementation override fun releaseInterface(intf: UsbInterface): Boolean {
            events += "release:${intf.id}"; claimed = false; return true
        }
    }
    private val connection get() = Shadow.newInstanceOf(UsbDeviceConnection::class.java)
    private val intf get() = ReflectionHelpers.callConstructor(UsbInterface::class.java,
        ClassParameter.from(Int::class.javaPrimitiveType, 7), ClassParameter.from(Int::class.javaPrimitiveType, 0),
        ClassParameter.from(String::class.java, "Synthetic HID"), ClassParameter.from(Int::class.javaPrimitiveType, 3),
        ClassParameter.from(Int::class.javaPrimitiveType, 0), ClassParameter.from(Int::class.javaPrimitiveType, 0))
    @Before fun reset() {
        Connection.events.clear(); Connection.claimed = false; Connection.allowClaim = true; Connection.failRead = false
        Connection.report = byteArrayOf(0x06, 0xd0.toByte(), 0xf1.toByte(), 0x09, 0x01, 0xa1.toByte(), 0x01)
    }
    @Test fun descriptorIsReadOnlyAfterForceClaimAndFidoInterfaceStaysClaimed() {
        assertTrue(UsbTransport.claimFidoInterface(connection, intf))
        assertEquals(listOf("claim:7:true", "descriptor:7"), Connection.events)
        assertTrue(Connection.claimed)
    }
    @Test fun unrelatedHidInterfaceIsReleased() {
        Connection.report = byteArrayOf(0x05, 0x01, 0x09, 0x06, 0xa1.toByte(), 0x01)
        assertFalse(UsbTransport.claimFidoInterface(connection, intf))
        assertEquals(listOf("claim:7:true", "descriptor:7", "release:7"), Connection.events)
    }
    @Test fun failedClaimNeverReadsDescriptor() {
        Connection.allowClaim = false
        assertThrows(java.io.IOException::class.java) { UsbTransport.claimFidoInterface(connection, intf) }
        assertEquals(listOf("claim:7:true"), Connection.events)
    }
    @Test fun descriptorExceptionStillReleasesInterface() {
        Connection.failRead = true
        assertThrows(IllegalStateException::class.java) { UsbTransport.claimFidoInterface(connection, intf) }
        assertFalse(Connection.claimed)
        assertEquals("release:7", Connection.events.last())
    }
}
