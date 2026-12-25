package io.github.antonldev.radiodroid3

import android.content.Context

/** Popular stations bundled with the app, used when nothing else matches a voice request. */
class FallbackStationsManager(ctx: Context) :
    StationSaveManager(ctx, RawResourceStationStore(ctx, R.raw.fallback_stations))
