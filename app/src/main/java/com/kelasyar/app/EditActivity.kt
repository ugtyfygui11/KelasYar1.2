package com.kelasyar.app

import android.app.TimePickerDialog
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import java.util.Calendar
import java.util.Locale

class EditActivity : BaseActivity() {
    private var item: ClassItem? = null
    private var start = ""
    private var end = ""
    private var idSel = ""
    private var btnSel = ""
    private var leadIdx = 0
    private var nidAllInitial = false
    private val dayChips = LinkedHashMap<Int, Chip>()
    private val leadChips = mutableListOf<Chip>()
    private val leads = listOf(0, 2, 5, 10)

    private lateinit var btnStart: MaterialButton
    private lateinit var btnEnd: MaterialButton
    private lateinit var edUrl: TextInputEditText
    private lateinit var tvIdSel: TextView
    private lateinit var tvBtnSel: TextView

    private val pickLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            val sel = r.data?.getStringExtra("sel").orEmpty()
            if (r.data?.getStringExtra("kind") == "btn") btnSel = sel else idSel = sel
            refreshSel()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit)

        val id = intent.getStringExtra("id")
        item = Store.classes(this).firstOrNull { it.id == id }
        findViewById<TextView>(R.id.tvFormTitle).setText(if (item == null) R.string.new_class else R.string.edit_class)

        // days (Persian weeks start on Saturday)
        val group = findViewById<ChipGroup>(R.id.chipDays)
        val order = if (Fmt.isFa(this))
            listOf(Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY)
        else
            listOf(Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY)
        for (d in order) {
            val chip = layoutInflater.inflate(R.layout.item_chip, group, false) as Chip
            chip.text = getString(dayRes(d))
            dayChips[d] = chip
            group.addView(chip)
        }

        // open early
        val leadGroup = findViewById<ChipGroup>(R.id.chipLead)
        leadGroup.isSingleSelection = true
        leadGroup.isSelectionRequired = true
        val leadLabels = listOf(R.string.lead_0, R.string.lead_2, R.string.lead_5, R.string.lead_10)
        for ((i, r) in leadLabels.withIndex()) {
            val chip = layoutInflater.inflate(R.layout.item_chip, leadGroup, false) as Chip
            chip.text = getString(r)
            chip.setOnCheckedChangeListener { _, on -> if (on) leadIdx = i }
            leadChips.add(chip)
            leadGroup.addView(chip)
        }

        btnStart = findViewById(R.id.btnStart)
        btnEnd = findViewById(R.id.btnEnd)
        edUrl = findViewById(R.id.edUrl)
        tvIdSel = findViewById(R.id.tvIdSel)
        tvBtnSel = findViewById(R.id.tvBtnSel)
        val edName = findViewById<TextInputEditText>(R.id.edName)
        val edNid = findViewById<TextInputEditText>(R.id.edNid)
        val cbAll = findViewById<MaterialCheckBox>(R.id.cbAll)
        val swRetry = findViewById<MaterialSwitch>(R.id.swRetry)

        val shared = Store.sharedNid(this)
        val cur = item
        if (savedInstanceState != null) {
            // screen rotated / theme changed: keep what was picked
            start = savedInstanceState.getString("start", "") ?: ""
            end = savedInstanceState.getString("end", "") ?: ""
            idSel = savedInstanceState.getString("idSel", "") ?: ""
            btnSel = savedInstanceState.getString("btnSel", "") ?: ""
            leadIdx = savedInstanceState.getInt("lead", 0)
            nidAllInitial = savedInstanceState.getBoolean("nidAllInitial", false)
            val days = savedInstanceState.getIntegerArrayList("days") ?: arrayListOf()
            dayChips.forEach { (d, c) -> c.isChecked = days.contains(d) }
        } else if (cur != null) {
            edName.setText(cur.name)
            edUrl.setText(cur.url)
            dayChips.forEach { (d, c) -> c.isChecked = cur.days.contains(d) }
            start = cur.start
            end = cur.end
            leadIdx = leads.indexOf(cur.lead).coerceAtLeast(0)
            val nid = Store.nid(this, cur.id)
            edNid.setText(nid)
            cbAll.isChecked = shared.isNotEmpty() && nid == shared
            nidAllInitial = cbAll.isChecked
            swRetry.isChecked = cur.retry
            idSel = cur.idSel
            btnSel = cur.btnSel
            if (idSel.isNotEmpty() || btnSel.isNotEmpty()) openAdvanced(true)
        } else {
            // new classes start with the shared national ID
            edNid.setText(shared)
            cbAll.isChecked = shared.isNotEmpty()
            nidAllInitial = cbAll.isChecked
        }
        leadChips[leadIdx.coerceIn(0, leadChips.size - 1)].isChecked = true
        refreshTimes()
        refreshSel()

        btnStart.setOnClickListener { pickTime(start, false) }
        btnEnd.setOnClickListener { pickTime(end, true) }
        findViewById<View>(R.id.advHeader).setOnClickListener {
            openAdvanced(findViewById<View>(R.id.advBody).visibility != View.VISIBLE)
        }
        findViewById<View>(R.id.btnPickId).setOnClickListener { pick("id") }
        findViewById<View>(R.id.btnPickBtn).setOnClickListener { pick("btn") }
        findViewById<View>(R.id.btnResetId).setOnClickListener { idSel = ""; refreshSel() }
        findViewById<View>(R.id.btnResetBtn).setOnClickListener { btnSel = ""; refreshSel() }
        findViewById<View>(R.id.btnCancel).setOnClickListener { finish() }
        findViewById<View>(R.id.btnSave).setOnClickListener {
            save(edName.text.toString().trim(), edUrl.text.toString().trim(), edNid.text.toString().trim(),
                cbAll.isChecked, swRetry.isChecked)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("start", start)
        outState.putString("end", end)
        outState.putString("idSel", idSel)
        outState.putString("btnSel", btnSel)
        outState.putInt("lead", leadIdx)
        outState.putBoolean("nidAllInitial", nidAllInitial)
        outState.putIntegerArrayList("days", ArrayList(dayChips.filter { it.value.isChecked }.keys))
    }

    private fun dayRes(d: Int): Int = when (d) {
        Calendar.SATURDAY -> R.string.day_sat
        Calendar.SUNDAY -> R.string.day_sun
        Calendar.MONDAY -> R.string.day_mon
        Calendar.TUESDAY -> R.string.day_tue
        Calendar.WEDNESDAY -> R.string.day_wed
        Calendar.THURSDAY -> R.string.day_thu
        else -> R.string.day_fri
    }

    private fun openAdvanced(open: Boolean) {
        findViewById<View>(R.id.advBody).visibility = if (open) View.VISIBLE else View.GONE
        findViewById<ImageView>(R.id.advChevron).rotation = if (open) 180f else 0f
    }

    private fun refreshTimes() {
        btnStart.text = if (start.isEmpty()) getString(R.string.f_not_set) else Fmt.digits(this, start)
        btnEnd.text = if (end.isEmpty()) getString(R.string.f_not_set) else Fmt.digits(this, end)
    }

    private fun refreshSel() {
        tvIdSel.text = if (idSel.isEmpty()) getString(R.string.adv_auto) else idSel
        tvBtnSel.text = if (btnSel.isEmpty()) getString(R.string.adv_auto) else btnSel
    }

    private fun pickTime(current: String, isEnd: Boolean) {
        val now = Calendar.getInstance()
        val (h, m) = if (current.isEmpty()) Pair(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)) else Times.parse(current)
        val dlg = TimePickerDialog(this, { _, hh, mm ->
            val v = String.format(Locale.US, "%02d:%02d", hh, mm)
            if (isEnd) end = v else start = v
            refreshTimes()
        }, h, m, true)
        if (isEnd) {
            dlg.setButton(DialogInterface.BUTTON_NEUTRAL, getString(R.string.clear)) { _, _ ->
                end = ""
                refreshTimes()
            }
        }
        dlg.show()
    }

    private fun fixUrl(raw: String): String =
        if (raw.matches(Regex("^https?://.*", RegexOption.IGNORE_CASE))) raw else "https://$raw"

    private fun pick(kind: String) {
        val raw = edUrl.text.toString().trim()
        if (raw.isEmpty()) return toast(R.string.adv_need_url)
        pickLauncher.launch(Intent(this, PickActivity::class.java).putExtra("url", fixUrl(raw)).putExtra("kind", kind))
    }

    private fun toast(r: Int) = Toast.makeText(this, r, Toast.LENGTH_SHORT).show()

    private fun save(name: String, rawUrl: String, rawNid: String, all: Boolean, retry: Boolean) {
        if (name.isEmpty()) return toast(R.string.e_name)
        if (rawUrl.isEmpty()) return toast(R.string.e_url)
        val url = fixUrl(rawUrl)
        val days = dayChips.filter { it.value.isChecked }.keys.toList()
        if (days.isEmpty()) return toast(R.string.e_days)
        if (start.isEmpty()) return toast(R.string.e_start)
        val nid = Fmt.latin(rawNid) // Persian keyboards type Persian digits
        if (nid.isNotEmpty() && !nid.matches(Regex("^\\d{10}$"))) return toast(R.string.e_nid)

        val list = Store.classes(this)
        val id = item?.id ?: ("c" + java.lang.Long.toString(System.currentTimeMillis(), 36))
        val updated = ClassItem(id, name, url, days, start, end, leads[leadIdx.coerceIn(0, leads.size - 1)], retry, idSel, btnSel)
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = updated else list.add(updated)
        Store.save(this, list)
        Store.setNid(this, id, nid)

        if (all && nid.isNotEmpty()) {
            list.forEach { Store.setNid(this, it.id, nid) }
            Store.setSharedNid(this, nid)
        } else if (nidAllInitial && !all) {
            Store.setSharedNid(this, "") // the person switched "all classes" off
        }
        Scheduler.scheduleAll(this)
        finish()
    }
}
