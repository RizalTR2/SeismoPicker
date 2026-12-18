package com.example.seismopicking

import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

data class WaveData(val fileName: String, val times: List<String>, val values: List<Float>)
data class PhasePick(val component: String, val phase: String, val index: Int, val time: String, val fileName: String)

class MainActivity : AppCompatActivity() {

    private lateinit var chartX: WaveformView
    private lateinit var chartY: WaveformView
    private lateinit var chartZ: WaveformView
    private lateinit var txtStatus: TextView
    private lateinit var txtSelected: TextView

    private val waves = mutableMapOf<String, WaveData>()
    private val picks = mutableListOf<PhasePick>()
    private var activeComponent = "X"
    private var selectedIndex: Int? = null
    private var viewportStart = 0f
    private var viewportEnd = 100f
    private var updatingViewport = false

    private val loadX = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadWave("X", uri)
    }
    private val loadY = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadWave("Y", uri)
    }
    private val loadZ = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadWave("Z", uri)
    }
    private val exportFile = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) writeExport(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        chartX = findViewById(R.id.chartX)
        chartY = findViewById(R.id.chartY)
        chartZ = findViewById(R.id.chartZ)
        txtStatus = findViewById(R.id.txtStatus)
        txtSelected = findViewById(R.id.txtSelected)

        setupChart(chartX, "X")
        setupChart(chartY, "Y")
        setupChart(chartZ, "Z")

        findViewById<Button>(R.id.btnLoadX).setOnClickListener { loadX.launch(arrayOf("*/*")) }
        findViewById<Button>(R.id.btnLoadY).setOnClickListener { loadY.launch(arrayOf("*/*")) }
        findViewById<Button>(R.id.btnLoadZ).setOnClickListener { loadZ.launch(arrayOf("*/*")) }

        findViewById<Button>(R.id.btnPickP).setOnClickListener { addPick("P") }
        findViewById<Button>(R.id.btnPickS).setOnClickListener { addPick("S") }
        findViewById<Button>(R.id.btnUndo).setOnClickListener { undoPick() }
        findViewById<Button>(R.id.btnClear).setOnClickListener { clearPicks() }
        findViewById<Button>(R.id.btnExport).setOnClickListener {
            if (picks.isEmpty()) {
                toast("Belum ada picking untuk diekspor.")
            } else {
                exportFile.launch("SeismoPicking_Results.txt")
            }
        }
        refreshMarkers()
    }

    private fun setupChart(chart: WaveformView, component: String) {
        chart.component = component
        chart.onSampleSelected = { index ->
            activeComponent = component
            selectedIndex = index
            val wave = waves[component]
            val time = wave?.times?.getOrNull(index) ?: index.toString()
            txtSelected.text = "Terpilih: Komponen $component | Sample ${index + 1} | Waktu $time"
            refreshSelected()
        }
        chart.onViewportChanged = { start, end ->
            if (!updatingViewport) {
                viewportStart = start
                viewportEnd = end
                updatingViewport = true
                listOf(chartX, chartY, chartZ).filter { it !== chart }.forEach {
                    it.setViewport(start, end)
                }
                updatingViewport = false
            }
        }
    }

    private fun loadWave(component: String, uri: Uri) {
        try {
            val displayName = queryDisplayName(uri) ?: "$component data"
            val stream = contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("File tidak dapat dibuka.")
            val parsed = stream.bufferedReader().use { parseAscii(it, displayName) }
            if (parsed.values.isEmpty()) throw IllegalArgumentException("Tidak ditemukan data numerik.")

            waves[component] = parsed
            picks.removeAll { it.component == component }
            val chart = chartFor(component)
            chart.setSamples(parsed.values)
            chart.setViewport(0f, maxOf(10f, parsed.values.lastIndex.toFloat()))
            viewportStart = 0f
            viewportEnd = maxOf(10f, parsed.values.lastIndex.toFloat())
            syncViewport()
            selectedIndex = null
            txtSelected.text = "Titik terpilih: -"
            refreshMarkers()
            txtStatus.text = "X: ${waves["X"]?.values?.size ?: 0} sampel | " +
                "Y: ${waves["Y"]?.values?.size ?: 0} sampel | " +
                "Z: ${waves["Z"]?.values?.size ?: 0} sampel"
            toast("File $component berhasil dibaca: ${parsed.values.size} sampel.")
        } catch (e: Exception) {
            toast("Gagal membaca file $component: ${e.message}")
        }
    }

    private fun parseAscii(reader: BufferedReader, fileName: String): WaveData {
        val times = mutableListOf<String>()
        val values = mutableListOf<Float>()

        reader.forEachLine { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isBlank() || line.startsWith("#") || line.startsWith("//")) return@forEachLine

            val tokens = line.split(Regex("[,;\\t ]+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return@forEachLine

            // Kolom terakhir yang dapat dibaca sebagai angka dipakai sebagai amplitudo.
            val numericIndex = tokens.indexOfLast { token ->
                token.replace("D", "E", ignoreCase = true).toFloatOrNull() != null
            }
            if (numericIndex < 0) return@forEachLine

            val value = tokens[numericIndex].replace("D", "E", ignoreCase = true).toFloatOrNull()
                ?: return@forEachLine
            val time = if (numericIndex > 0) tokens[0] else (values.size.toString())
            times.add(time)
            values.add(value)
        }
        return WaveData(fileName, times, values)
    }

    private fun addPick(phase: String) {
        val index = selectedIndex
        val wave = waves[activeComponent]
        if (index == null || wave == null) {
            toast("Pilih titik pada salah satu grafik terlebih dahulu.")
            return
        }
        val time = wave.times.getOrNull(index) ?: index.toString()
        picks.add(PhasePick(activeComponent, phase, index, time, wave.fileName))
        refreshMarkers()
        toast("Picking $phase pada komponen $activeComponent: $time")
    }

    private fun undoPick() {
        if (picks.isEmpty()) {
            toast("Tidak ada picking untuk di-undo.")
            return
        }
        val removed = picks.removeAt(picks.lastIndex)
        refreshMarkers()
        toast("Undo ${removed.phase} ${removed.component}.")
    }

    private fun clearPicks() {
        picks.clear()
        refreshMarkers()
        toast("Semua picking dihapus.")
    }

    private fun refreshMarkers() {
        val markers = picks.map { PickMarker(it.component, it.phase, it.index, it.time) }
        listOf(chartX, chartY, chartZ).forEach { it.setPickMarkers(markers) }
        refreshSelected()
    }

    private fun refreshSelected() {
        listOf(chartX, chartY, chartZ).forEach { it.setSelected(selectedIndex) }
    }

    private fun syncViewport() {
        updatingViewport = true
        listOf(chartX, chartY, chartZ).forEach { it.setViewport(viewportStart, viewportEnd) }
        updatingViewport = false
    }

    private fun chartFor(component: String): WaveformView =
        when (component) {
            "X" -> chartX
            "Y" -> chartY
            else -> chartZ
        }

    private fun writeExport(uri: Uri) {
        try {
            val output = contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Tidak dapat membuat file output.")
            output.bufferedWriter().use { writer ->
                writer.appendLine("SEISMO PICKING RESULTS")
                writer.appendLine("Komponen\tNamaFile\tP_Time\tS_Time")
                listOf("X", "Y", "Z").forEach { component ->
                    val wave = waves[component]
                    val p = picks.lastOrNull { it.component == component && it.phase == "P" }?.time ?: "-"
                    val s = picks.lastOrNull { it.component == component && it.phase == "S" }?.time ?: "-"
                    writer.appendLine(
                        "$component\t${wave?.fileName ?: "-"}\t$p\t$s"
                    )
                }
                writer.appendLine()
                writer.appendLine("DETAIL PICKING")
                writer.appendLine("Komponen\tFase\tSample\tWaktu\tNamaFile")
                picks.forEach { pick ->
                    writer.appendLine(
                        "${pick.component}\t${pick.phase}\t${pick.index + 1}\t${pick.time}\t${pick.fileName}"
                    )
                }
            }
            toast("Hasil picking berhasil disimpan.")
        } catch (e: Exception) {
            toast("Gagal menyimpan: ${e.message}")
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
