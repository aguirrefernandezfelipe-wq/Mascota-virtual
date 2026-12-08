package com.mascota.virtual

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/** Pantalla principal: editor de la mascota + recordatorios y alarmas. */
class MainActivity : Activity() {

    companion object {
        private const val PICK_FACE = 42
        private const val PICK_BODY = 43

        // Paleta: oscuro minimalista con acento degradado
        private val BG = Color.parseColor("#0E0F1A")
        private val CARD = Color.parseColor("#1A1C2B")
        private val CHIP = Color.parseColor("#24273A")
        private val TEXT = Color.WHITE
        private val SUB = Color.parseColor("#9AA0B8")
        private val A1 = Color.parseColor("#7C5CFF")
        private val A2 = Color.parseColor("#FF5CA8")
    }

    private var config = CharacterConfig()
    private lateinit var preview: CharacterPreview
    private lateinit var options: LinearLayout
    private lateinit var nameField: EditText
    private lateinit var petTab: LinearLayout
    private lateinit var remTab: LinearLayout
    private lateinit var remList: LinearLayout
    private lateinit var tabButtons: List<TextView>
    private var hasOfficial = false

    private val dp: Float get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        config = CharacterConfig.load(this)
        hasOfficial = PetSprites(this).available
        if (!hasOfficial && config.species == CharacterConfig.OFICIAL) {
            config = config.copy(species = CharacterConfig.PERSONA)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(24), px(20), px(32))
        }
        root.addView(text("MASCOTA VIRTUAL", 12f, SUB).apply { letterSpacing = 0.25f })
        root.addView(text("Tu compañero", 30f, TEXT, bold = true).apply {
            setPadding(0, px(2), 0, px(16))
        })

        // Pestañas
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(CARD, 24)
            setPadding(px(4), px(4), px(4), px(4))
        }
        tabButtons = listOf("Mi mascota", "Recordatorios").mapIndexed { i, label ->
            text(label, 15f, TEXT, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(0, px(10), 0, px(10))
                setOnClickListener { showTab(i) }
            }.also { tabs.addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)) }
        }
        root.addView(tabs)
        root.addView(space(18))

        petTab = buildPetTab()
        remTab = buildRemindersTab()
        root.addView(petTab)
        root.addView(remTab)
        showTab(0)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(root)
        })
    }

    private fun showTab(i: Int) {
        petTab.visibility = if (i == 0) View.VISIBLE else View.GONE
        remTab.visibility = if (i == 1) View.VISIBLE else View.GONE
        tabButtons.forEachIndexed { idx, tv ->
            tv.background = if (idx == i) gradient(20) else null
            tv.setTextColor(if (idx == i) TEXT else SUB)
        }
        if (i == 1) renderReminders()
    }

    // =====================================================================
    // Pestaña: Mi mascota
    // =====================================================================

    private fun buildPetTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Vista previa en una tarjeta con degradado suave
        val card = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2A2160"), Color.parseColor("#1A1C2B"), Color.parseColor("#3A1D3F"))
            ).apply { cornerRadius = 28 * dp }
        }
        preview = CharacterPreview(this)
        preview.renderer.config = config
        preview.renderer.face = FacePhoto.load(this)
        preview.renderer.body = BodyPhoto.load(this)
        card.addView(preview, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, px(250)
        ).apply { setMargins(0, px(10), 0, px(10)) })
        tab.addView(card)
        tab.addView(text("Toca la mascota para que salte", 12f, SUB).apply {
            gravity = Gravity.CENTER
            setPadding(0, px(8), 0, px(6))
        })

        nameField = input("Nombre de tu mascota").apply { setText(config.name) }
        tab.addView(label("Nombre"))
        tab.addView(nameField)

        // Tamaño (tope: 10% de la pantalla)
        val sizeLabel = label("Tamaño · ${config.size}%")
        tab.addView(sizeLabel)
        tab.addView(SeekBar(this).apply {
            min = CharacterConfig.SIZE_MIN
            max = CharacterConfig.SIZE_MAX
            progress = config.size.coerceIn(CharacterConfig.SIZE_MIN, CharacterConfig.SIZE_MAX)
            progressTintList = ColorStateList.valueOf(A2)
            thumbTintList = ColorStateList.valueOf(TEXT)
            progressBackgroundTintList = ColorStateList.valueOf(CHIP)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, value: Int, fromUser: Boolean) {
                    config = config.copy(size = value)
                    sizeLabel.text = "Tamaño · $value%"
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })

        options = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tab.addView(options)
        buildOptions()

        tab.addView(space(24))
        tab.addView(primaryButton("Guardar y activar") {
            config = config.copy(name = nameField.text.toString().trim().ifEmpty { "Mascota" })
            config.save(this)
            startPet()
        })
        tab.addView(space(10))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(ghostButton("Quitar mascota") {
            stopService(Intent(this, PetService::class.java))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = px(8) })
        row.addView(ghostButton("Reaccionar a apps") {
            Toast.makeText(this, "Busca \"Mascota Virtual\" y activa el acceso al uso", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tab.addView(row)
        return tab
    }

    private fun buildOptions() {
        options.removeAllViews()
        val species = if (hasOfficial) CharacterConfig.SPECIES else CharacterConfig.SPECIES.dropLast(1)
        textRow("Tipo", species, config.species) { config.copy(species = it) }

        when (config.species) {
            CharacterConfig.OFICIAL -> {
                options.addView(hint("Usa el personaje 3D incluido en la app."))
                return
            }
            CharacterConfig.FOTO_CUERPO -> {
                options.addView(label("Tu foto de cuerpo completo"))
                options.addView(hint("De pie, cuerpo entero y fondo despejado. El fondo se quita solo, dentro del celular."))
                options.addView(space(8))
                options.addView(ghostButton(if (preview.renderer.body == null) "Elegir foto" else "Cambiar foto") {
                    pickPhoto(PICK_BODY)
                })
                return
            }
            CharacterConfig.FOTO -> {
                options.addView(label("Tu foto"))
                options.addView(hint("Se busca la cara automáticamente."))
                options.addView(space(8))
                options.addView(ghostButton(if (preview.renderer.face == null) "Elegir foto" else "Cambiar foto") {
                    pickPhoto(PICK_FACE)
                })
                colorRow("Manos", CharacterConfig.SKIN, config.bodyColor) { config.copy(bodyColor = it) }
                colorRow("Ropa", CharacterConfig.OUTFIT, config.outfitColor) { config.copy(outfitColor = it) }
                textRow("Accesorio", listOf("Nada", "Jockey", "Gorro", "Corona"),
                    config.accessory, ids = listOf(0, 3, 4, 5)) { config.copy(accessory = it) }
                return
            }
        }

        val person = config.isPerson
        colorRow(if (person) "Piel" else "Pelaje",
            if (person) CharacterConfig.SKIN else CharacterConfig.FUR, config.bodyColor) {
            config.copy(bodyColor = it)
        }
        if (person) {
            textRow("Peinado", CharacterConfig.HAIR_STYLES, config.hairStyle) { config.copy(hairStyle = it) }
            colorRow("Color de pelo", CharacterConfig.HAIR_COLORS, config.hairColor) { config.copy(hairColor = it) }
        }
        colorRow(if (person) "Ropa" else "Collar", CharacterConfig.OUTFIT, config.outfitColor) {
            config.copy(outfitColor = it)
        }
        textRow("Ojos", CharacterConfig.EYES, config.eyes) { config.copy(eyes = it) }
        textRow("Accesorio", CharacterConfig.ACCESSORIES, config.accessory) { config.copy(accessory = it) }
    }

    private fun refresh() {
        preview.renderer.config = config
        buildOptions()
    }

    private fun textRow(
        title: String, items: List<String>, selected: Int,
        ids: List<Int>? = null, onPick: (Int) -> CharacterConfig
    ) {
        options.addView(label(title))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEachIndexed { idx, txt ->
            val i = ids?.getOrNull(idx) ?: idx
            row.addView(chip(txt, i == selected) { config = onPick(i); refresh() },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = px(8) })
        }
        options.addView(scrollRow(row))
    }

    private fun colorRow(title: String, colors: List<Int>, selected: Int, onPick: (Int) -> CharacterConfig) {
        options.addView(label(title))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        colors.forEachIndexed { i, color ->
            val sel = i == selected
            row.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    setStroke(px(if (sel) 3 else 1), if (sel) A2 else Color.parseColor("#3A3D52"))
                }
                setOnClickListener { config = onPick(i); refresh() }
            }, LinearLayout.LayoutParams(px(38), px(38)).apply { marginEnd = px(10) })
        }
        options.addView(scrollRow(row))
    }

    // =====================================================================
    // Pestaña: Recordatorios y alarmas
    // =====================================================================

    private fun buildRemindersTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text("Recordatorios\ny alarmas", 22f, TEXT, bold = true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(chip("+ Nuevo", true) { newReminderDialog() })
        tab.addView(header)
        tab.addView(hint("Tu mascota aparece y te avisa con un globito 🐾"))
        tab.addView(space(14))
        remList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tab.addView(remList)
        return tab
    }

    private fun renderReminders() {
        remList.removeAllViews()
        if (!Reminders.canExact(this)) {
            remList.addView(card().apply {
                addView(text("Para que suenen a la hora exacta, activa \"Alarmas y recordatorios\".", 14f, TEXT))
                addView(space(8))
                addView(ghostButton("Activar") {
                    if (Build.VERSION.SDK_INT >= 31) {
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                    }
                })
            })
            remList.addView(space(10))
        }
        val list = Reminders.all(this)
        if (list.isEmpty()) {
            remList.addView(card().apply {
                gravity = Gravity.CENTER
                addView(text("⏰", 34f, TEXT).apply { gravity = Gravity.CENTER })
                addView(text("Aún no tienes recordatorios", 16f, TEXT, bold = true).apply { gravity = Gravity.CENTER })
                addView(text("Toca \"+ Nuevo\" para crear el primero", 13f, SUB).apply { gravity = Gravity.CENTER })
            })
            return
        }
        list.forEach { r ->
            val row = card().apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(text(r.timeText(), 28f, TEXT, bold = true))
            info.addView(text(r.text, 15f, TEXT))
            info.addView(text(
                (if (r.alarm) "⏰ Alarma" else "🔔 Recordatorio") + " · " +
                    (if (r.daily) "Todos los días" else "Una vez"),
                12f, SUB
            ).apply { setPadding(0, px(4), 0, 0) })
            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text("✕", 18f, SUB).apply {
                setPadding(px(14), px(8), px(4), px(8))
                setOnClickListener {
                    Reminders.remove(this@MainActivity, r.id)
                    renderReminders()
                }
            })
            remList.addView(row)
            remList.addView(space(10))
        }
    }

    private fun newReminderDialog() {
        val now = Calendar.getInstance()
        var hour = (now.get(Calendar.HOUR_OF_DAY) + 1) % 24
        var minute = 0
        var alarm = false
        var daily = false

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(8), px(20), px(4))
        }
        val textField = input("¿Qué te recuerdo? Ej: tomar agua")
        box.addView(textField)
        box.addView(space(12))
        val timeBtn = ghostButton("⏰  %02d:%02d".format(hour, minute)) {}
        timeBtn.setOnClickListener {
            TimePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert, { _, h, m ->
                hour = h; minute = m
                timeBtn.text = "⏰  %02d:%02d".format(h, m)
            }, hour, minute, true).show()
        }
        box.addView(timeBtn)
        box.addView(label("Tipo"))
        box.addView(segmented(listOf("Recordatorio", "Alarma")) { alarm = it == 1 })
        box.addView(label("Repetir"))
        box.addView(segmented(listOf("Una vez", "Todos los días")) { daily = it == 1 })

        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Nuevo recordatorio")
            .setView(box)
            .setPositiveButton("Guardar") { _, _ ->
                val t = textField.text.toString().trim()
                if (t.isEmpty()) {
                    Toast.makeText(this, "Escribe qué te recuerdo", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val r = Reminders.add(this, t, hour, minute, daily, alarm)
                Toast.makeText(this, "Listo, te aviso a las ${r.timeText()} 🐾", Toast.LENGTH_SHORT).show()
                renderReminders()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun segmented(items: List<String>, onPick: (Int) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chips = mutableListOf<TextView>()
        items.forEachIndexed { i, label ->
            val c = chip(label, i == 0) {}
            c.setOnClickListener {
                chips.forEachIndexed { j, other -> styleChip(other, j == i) }
                onPick(i)
            }
            chips += c
            row.addView(c, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = px(8) })
        }
        return row
    }

    // =====================================================================
    // Fotos
    // =====================================================================

    private fun pickPhoto(code: Int) {
        val intent = Intent(Intent.ACTION_GET_CONTENT)
            .setType("image/*")
            .addCategory(Intent.CATEGORY_OPENABLE)
        @Suppress("DEPRECATION")
        startActivityForResult(Intent.createChooser(intent, "Elige una foto"), code)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            PICK_FACE -> {
                Toast.makeText(this, "Buscando la cara...", Toast.LENGTH_SHORT).show()
                FacePhoto.process(this, uri) { ok, faceFound ->
                    if (!ok) {
                        Toast.makeText(this, "No pude abrir esa foto", Toast.LENGTH_LONG).show()
                        return@process
                    }
                    preview.renderer.face = FacePhoto.load(this)
                    Toast.makeText(
                        this,
                        if (faceFound) "¡Listo! Encontré la cara 😄" else "No vi una cara; usé el centro de la foto",
                        Toast.LENGTH_LONG
                    ).show()
                    refresh()
                }
            }
            PICK_BODY -> {
                Toast.makeText(this, "Quitando el fondo...", Toast.LENGTH_SHORT).show()
                BodyPhoto.process(this, uri) { ok, msg ->
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    if (ok) {
                        preview.renderer.body = BodyPhoto.load(this)
                        refresh()
                    }
                }
            }
        }
    }

    // =====================================================================
    // Activar
    // =====================================================================

    private fun startPet() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Activa \"Mostrar sobre otras apps\" y vuelve", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        // Reinicia el servicio para que tome el personaje nuevo y los permisos recién dados
        stopService(Intent(this, PetService::class.java))
        startForegroundService(Intent(this, PetService::class.java))
        moveTaskToBack(true)
    }

    // =====================================================================
    // Piezas visuales
    // =====================================================================

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun label(s: String) = text(s, 13f, SUB, bold = true).apply {
        setPadding(0, px(16), 0, px(8))
    }

    private fun hint(s: String) = text(s, 13f, SUB).apply { setPadding(0, px(2), 0, 0) }

    private fun input(hintText: String) = EditText(this).apply {
        hint = hintText
        setHintTextColor(Color.parseColor("#6B7090"))
        setTextColor(TEXT)
        textSize = 16f
        setSingleLine()
        background = rounded(CARD, 16)
        setPadding(px(16), px(14), px(16), px(14))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * dp
    }

    private fun gradient(radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(A1, A2)
    ).apply { cornerRadius = radius * dp }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(CARD, 22)
        setPadding(px(18), px(16), px(18), px(16))
    }

    private fun chip(s: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = s
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(px(16), px(9), px(16), px(9))
        styleChip(this, selected)
        setOnClickListener { onClick() }
    }

    private fun styleChip(tv: TextView, selected: Boolean) {
        tv.background = if (selected) gradient(20) else rounded(CHIP, 20)
        tv.setTextColor(if (selected) TEXT else Color.parseColor("#C9CDE0"))
    }

    private fun primaryButton(s: String, onClick: () -> Unit) = text(s, 17f, TEXT, bold = true).apply {
        gravity = Gravity.CENTER
        background = gradient(30)
        setPadding(0, px(17), 0, px(17))
        elevation = 6 * dp
        setOnClickListener { onClick() }
    }

    private fun ghostButton(s: String, onClick: () -> Unit) = text(s, 14f, TEXT, bold = true).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(CARD)
            cornerRadius = 24 * dp
            setStroke(px(1), Color.parseColor("#3A3D52"))
        }
        setPadding(px(12), px(13), px(12), px(13))
        setOnClickListener { onClick() }
    }

    private fun scrollRow(row: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(row)
    }

    private fun space(h: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, px(h))
    }
}
