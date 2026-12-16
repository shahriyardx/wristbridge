package dev.wristbridge.link

import java.util.UUID

/** WristBridge's own GATT service, used by the iPhone app (protocol/README.md). */
object LinkUuids {
    val SERVICE: UUID = UUID.fromString("6E1A0001-7A6B-4C8E-9F3B-57A1B2C3D4E5")
    val CONTROL: UUID = UUID.fromString("6E1A0002-7A6B-4C8E-9F3B-57A1B2C3D4E5")
    val EVENTS: UUID = UUID.fromString("6E1A0003-7A6B-4C8E-9F3B-57A1B2C3D4E5")
    val L2CAP_PSM: UUID = UUID.fromString("6E1A0004-7A6B-4C8E-9F3B-57A1B2C3D4E5")
}
