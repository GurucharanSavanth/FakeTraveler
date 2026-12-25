package cl.coders.faketraveler.engine

import cl.coders.faketraveler.engine.geo.MockFix

/** Seam between the engine and LocationManager, fakeable in tests. */
interface ProviderSink {
    /** Idempotent: already-installed providers are left alone, so the mock never drops out. */
    fun install()
    fun push(fix: MockFix)
    fun uninstall()
}
