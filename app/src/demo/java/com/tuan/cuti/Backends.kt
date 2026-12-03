package com.tuan.cuti

import com.tuan.cuti.data.DemoBackend
import com.tuan.cuti.demo.DemoBackendImpl

/** APK DEMO: data contoh lokal, tanpa koneksi ke Microsoft/SharePoint. */
object Backends {
    val demo: DemoBackend? = DemoBackendImpl
}
