"""Bridge from the simulation to the head unit's (fake) Vehicle HAL over adb.

In a real car these signals come from ECUs over CAN, not from the cloud.
This bridge only exists so the scenario runner can play the car's part on
the Raspberry Pi: it writes speed, gear, parking brake, battery and range
into AAOS's fake VHAL with its `dumpsys ... --set` debug command.

Set ADB_SERIAL (e.g. 192.168.86.22:5555) to target a device; leave it unset
to disable the bridge (the API and dashboard still work).
"""
from __future__ import annotations

import asyncio
import logging
import os
import shutil

log = logging.getLogger("vhal")

VHAL_SERVICE = "android.hardware.automotive.vehicle.IVehicle/default"

# VehiclePropertyIds (AOSP 14)
PERF_VEHICLE_SPEED = 0x11600207  # float, m/s
GEAR_SELECTION = 0x11400400      # int, VehicleGear
CURRENT_GEAR = 0x11400401        # int, VehicleGear
PARKING_BRAKE_ON = 0x11200402    # bool
EV_BATTERY_LEVEL = 0x11600309    # float, Wh
RANGE_REMAINING = 0x11600308     # float, m

GEAR_PARK = 0x0004
GEAR_DRIVE = 0x0008


class VhalBridge:
    def __init__(self, serial: str | None = None, adb: str | None = None) -> None:
        self.serial = serial if serial is not None else os.environ.get("ADB_SERIAL")
        self.adb = adb or os.environ.get("ADB") or shutil.which("adb") or os.path.expanduser("~/android-sdk/platform-tools/adb")
        self._last: dict[int, str] = {}
        self.enabled = bool(self.serial) and os.path.exists(self.adb)
        self.last_error: str | None = None

    def status(self) -> dict:
        return {"enabled": self.enabled, "serial": self.serial, "last_error": self.last_error}

    async def push(self, values: dict[int, float | int | bool]) -> None:
        """Write changed values in one adb round-trip."""
        if not self.enabled:
            return
        cmds = []
        for prop, value in values.items():
            arg = self._format(prop, value)
            if self._last.get(prop) == arg:
                continue
            cmds.append(f"dumpsys {VHAL_SERVICE} --set {prop:#x} {arg} >/dev/null")
            self._last[prop] = arg
        if not cmds:
            return
        await self._run(["connect", self.serial] if ":" in (self.serial or "") else None)
        ok = await self._run(["-s", self.serial, "shell", " ; ".join(cmds)])
        if not ok:
            self._last.clear()  # retry everything next tick

    def reset_cache(self) -> None:
        self._last.clear()

    @staticmethod
    def _format(prop: int, value: float | int | bool) -> str:
        if prop in (PERF_VEHICLE_SPEED, EV_BATTERY_LEVEL, RANGE_REMAINING):
            return f"-f {float(value):.2f}"
        return f"-i {int(value)}"

    async def _run(self, args: list[str] | None) -> bool:
        if not args:
            return True
        try:
            proc = await asyncio.create_subprocess_exec(
                self.adb, *args, stdout=asyncio.subprocess.PIPE, stderr=asyncio.subprocess.PIPE
            )
            _, err = await asyncio.wait_for(proc.communicate(), timeout=10)
            if proc.returncode != 0:
                self.last_error = err.decode(errors="replace").strip()[:200]
                log.warning("adb %s failed: %s", args[:3], self.last_error)
                return False
            self.last_error = None
            return True
        except Exception as e:  # adb missing, timeout, device offline
            self.last_error = str(e)[:200]
            log.warning("adb error: %s", e)
            return False
