package com.tailscale.ipn.wear

import androidx.wear.tiles.*
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders
import androidx.wear.protolayout.DimensionBuilders.*
import androidx.wear.protolayout.LayoutElementBuilders as L
import androidx.wear.protolayout.ModifiersBuilders as M
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class DevicesTileService : TileService() {
  private val updating = AtomicBoolean(false)
  private val executor = Executors.newSingleThreadExecutor()

  override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
    val repository = MonitorRepository(this)
    val snapshot = repository.cached()
    if ((snapshot.updated == 0L || System.currentTimeMillis() - snapshot.updated >= 55_000) && updating.compareAndSet(false, true)) {
      executor.execute { try { repository.refresh() } finally { updating.set(false) } }
    }
    return Futures.immediateFuture(buildTile(snapshot))
  }

  internal fun buildTile(snapshot: DeviceSnapshot, appPackage: String = packageName): TileBuilders.Tile {
    val mint = 0xFF71EDC8.toInt()
    fun text(value: String, size: Float, color: Int = 0xFFEAF4F5.toInt()) = L.Text.Builder()
      .setText(value).setMaxLines(1).setOverflow(L.TEXT_OVERFLOW_ELLIPSIZE_END)
      .setFontStyle(L.FontStyle.Builder().setSize(sp(size)).setColor(ColorBuilders.argb(color)).build()).build()
    fun gap(size: Float) = L.Spacer.Builder().setHeight(dp(size)).build()
    val online = snapshot.devices.filter { it.online == true }
    val column = L.Column.Builder().setWidth(expand()).setHorizontalAlignment(L.HORIZONTAL_ALIGN_CENTER)
      .addContent(text("TAILMONITOR", 11f, 0xFF9BADBC.toInt())).addContent(gap(5f))
      .addContent(text(if (snapshot.updated == 0L) "—" else "${online.size} online", 28f, mint))
      .addContent(gap(8f))
    if (snapshot.updated == 0L) column.addContent(text("Open app to connect", 12f))
    else if (online.isEmpty()) column.addContent(text("No online devices", 12f))
    else online.take(3).forEach { column.addContent(text(it.hostname.ifBlank { it.name }, 13f)); column.addContent(gap(3f)) }
    val time = if (snapshot.updated == 0L) "Waiting for first sync" else
      (if (snapshot.error != null) "Saved · " else "Checked · ") + DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(snapshot.updated))
    column.addContent(gap(7f)).addContent(text(time, 10f, 0xFF9BADBC.toInt()))
    column.addContent(gap(5f)).addContent(text("Open Tailmonitor ›", 11f, mint))
    val action = ActionBuilders.LaunchAction.Builder().setAndroidActivity(ActionBuilders.AndroidActivity.Builder()
      .setPackageName(appPackage).setClassName(MonitorActivity::class.java.name).build()).build()
    val root = L.Box.Builder().setWidth(expand()).setHeight(expand())
      .setModifiers(M.Modifiers.Builder()
        .setBackground(M.Background.Builder().setColor(ColorBuilders.argb(0xFF080D14.toInt())).build())
        .setPadding(M.Padding.Builder().setAll(dp(25f)).build())
        .setClickable(M.Clickable.Builder().setId("open-tailmonitor").setOnClick(action).build())
        .setSemantics(M.Semantics.Builder().setContentDescription("Tailmonitor. ${online.size} online devices. Open app for details.").build()).build())
      .addContent(column.build()).build()
    return TileBuilders.Tile.Builder().setResourcesVersion("2")
      .setFreshnessIntervalMillis(60_000)
      .setTileTimeline(TimelineBuilders.Timeline.Builder().addTimelineEntry(TimelineBuilders.TimelineEntry.Builder()
        .setLayout(L.Layout.Builder().setRoot(root).build()).build()).build()).build()
  }

  override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
    Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("2").build())

  override fun onDestroy() { executor.shutdownNow(); super.onDestroy() }
}
