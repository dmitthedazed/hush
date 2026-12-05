package com.occaecat.hush.wear.hub

import com.occaecat.hush.Brands
import com.occaecat.hush.devices.DeviceDirectory
import com.occaecat.hush.devices.Shell

/**
 * Every brand that runs on a watch ([Brands]), for the standalone route. The watch keeps one pair of headphones of
 * its own; which brand they are is the directory's business, not the hub's.
 */
object WatchDevices : DeviceDirectory(Brands.on(Shell.WATCH))
