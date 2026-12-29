# Personal head-unit apps for the Raspberry Pi AAOS build.
# Personal project, not affiliated with Toyota.
PRODUCT_PACKAGES += \
    HeadUnitLauncher \
    HeadUnitWeatherMock

# Development: also run adbd on TCP 5555 (AAOS Settings has no Wireless
# debugging toggle). ro.adb.secure=1 turns on adb's RSA-key authorization
# (unset on this userdebug build), so a new computer must be approved with the
# on-screen "Allow debugging?" prompt instead of anyone on the LAN getting a
# root shell.
PRODUCT_SYSTEM_PROPERTIES += \
    service.adb.tcp.port=5555 \
    ro.adb.secure=1
