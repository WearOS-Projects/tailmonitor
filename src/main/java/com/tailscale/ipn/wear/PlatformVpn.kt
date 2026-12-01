package com.tailscale.ipn.wear

import android.content.Context

/** Presence is checked at runtime, not inferred from model, OS version, or an AppOp grant. */
internal fun platformVpnAvailable(context: Context): Boolean =
    runCatching { context.getSystemService("vpn_management") != null }.getOrDefault(false)
