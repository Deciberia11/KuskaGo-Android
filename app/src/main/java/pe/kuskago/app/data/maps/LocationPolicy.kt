package pe.kuskago.app.data.maps

object LocationPolicy {
    fun usable(ageMillis: Long, accuracy: Double, lat: Double, lon: Double): Boolean =
        ageMillis in 0L..120_000L && accuracy.isFinite() && accuracy in 0.0..1000.0 &&
        lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0
}
